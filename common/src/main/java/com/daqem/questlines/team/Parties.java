package com.daqem.questlines.team;

import com.daqem.knot.api.data.WorldData;
import com.daqem.questlines.Questlines;
import com.daqem.questlines.api.TeamProvider;
import com.daqem.questlines.engine.QuestEngine;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Questlines' built-in parties: {@code /questlines party create|invite|join|leave|list}. A party is identified by the
 * UUID of the player who created it and stored in world data ({@code <world>/data/questlines/parties.dat}).
 */
public final class Parties {

    /** A party and its members, the owner first. */
    public record Party(UUID id, UUID owner, List<UUID> members) {
        static final Codec<Party> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                UUIDUtil.CODEC.fieldOf("id").forGetter(Party::id),
                UUIDUtil.CODEC.fieldOf("owner").forGetter(Party::owner),
                UUIDUtil.CODEC.listOf().fieldOf("members").forGetter(Party::members)
        ).apply(instance, Party::new));

        public Party {
            members = List.copyOf(members);
        }
    }

    public enum Result { OK, ALREADY_IN_PARTY, NOT_IN_PARTY, NOT_INVITED, SELF }

    private static final Codec<Map<UUID, Party>> CODEC = Party.CODEC.listOf().xmap(
            list -> {
                Map<UUID, Party> map = new HashMap<>();
                list.forEach(party -> map.put(party.id(), party));
                return map;
            },
            map -> List.copyOf(map.values()));

    /** Holds the key so unit tests can use the rest of the class without a running Knot. */
    private static final class Storage {
        static final WorldData<Map<UUID, Party>> PARTIES =
                new WorldData<>(Questlines.API.getId("parties"), CODEC, Map::of);
    }

    /** Open invites, by invited player. Not saved: invites end with the server session. */
    private static final Map<UUID, UUID> INVITES = new ConcurrentHashMap<>();

    public static final TeamProvider PROVIDER = new TeamProvider() {
        @Override
        public @Nullable String team(ServerPlayer player) {
            MinecraftServer server = player.level().getServer();
            return server == null ? null : partyOf(server, player.getUUID()).map(party -> party.id().toString()).orElse(null);
        }

        @Override
        public Lookup offlineTeam(MinecraftServer server, NameAndId player) {
            return Lookup.of(partyOf(server, player.id()).map(party -> party.id().toString()).orElse(null));
        }
    };

    private Parties() {
    }

    public static Optional<Party> byId(MinecraftServer server, UUID id) {
        return Optional.ofNullable(Storage.PARTIES.get(server).get(id));
    }

    public static Optional<Party> partyOf(MinecraftServer server, UUID player) {
        for (Party party : Storage.PARTIES.get(server).values()) {
            if (party.members().contains(player)) {
                return Optional.of(party);
            }
        }
        return Optional.empty();
    }

    public static Result create(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        if (partyOf(server, player.getUUID()).isPresent()) {
            return Result.ALREADY_IN_PARTY;
        }
        Party party = new Party(player.getUUID(), player.getUUID(), List.of(player.getUUID()));
        Storage.PARTIES.update(server, parties -> with(parties, party.id(), party));
        QuestEngine.teamChanged(player);
        return Result.OK;
    }

    /** Invites {@code target} into {@code player}'s party. Any member can invite. */
    public static Result invite(ServerPlayer player, ServerPlayer target) {
        MinecraftServer server = player.level().getServer();
        if (player.getUUID().equals(target.getUUID())) {
            return Result.SELF;
        }
        Optional<Party> party = partyOf(server, player.getUUID());
        if (party.isEmpty()) {
            return Result.NOT_IN_PARTY;
        }
        if (partyOf(server, target.getUUID()).isPresent()) {
            return Result.ALREADY_IN_PARTY;
        }
        INVITES.put(target.getUUID(), party.get().id());
        return Result.OK;
    }

    /** The party the player has an open invite to, if it still exists. */
    public static Optional<Party> invite(MinecraftServer server, UUID player) {
        UUID id = INVITES.get(player);
        return id == null ? Optional.empty() : Optional.ofNullable(Storage.PARTIES.get(server).get(id));
    }

    /** The team id ({@code party:<id>}) the {@link #PROVIDER} reports for members of a party. */
    public static String teamId(Party party) {
        return "party:" + party.id();
    }

    /** Drops the player's open invite. */
    public static boolean decline(ServerPlayer player) {
        return INVITES.remove(player.getUUID()) != null;
    }

    /** Joins the party {@code inviter} belongs to, if {@code player} was invited into it. */
    public static Result join(ServerPlayer player, ServerPlayer inviter) {
        MinecraftServer server = player.level().getServer();
        Optional<Party> party = partyOf(server, inviter.getUUID());
        if (party.isEmpty()) {
            return partyOf(server, player.getUUID()).isPresent() ? Result.ALREADY_IN_PARTY : Result.NOT_INVITED;
        }
        return joinParty(player, party.get());
    }

    /** Joins the party the player has an open invite to. */
    public static Result joinInvited(ServerPlayer player) {
        Optional<Party> party = invite(player.level().getServer(), player.getUUID());
        return party.isEmpty() ? Result.NOT_INVITED : joinParty(player, party.get());
    }

    private static Result joinParty(ServerPlayer player, Party target) {
        MinecraftServer server = player.level().getServer();
        if (partyOf(server, player.getUUID()).isPresent()) {
            return Result.ALREADY_IN_PARTY;
        }
        Optional<Party> party = Optional.of(target);
        if (!party.get().id().equals(INVITES.get(player.getUUID()))) {
            return Result.NOT_INVITED;
        }
        INVITES.remove(player.getUUID());
        List<UUID> members = new ArrayList<>(party.get().members());
        members.add(player.getUUID());
        Party joined = new Party(party.get().id(), party.get().owner(), members);
        Storage.PARTIES.update(server, parties -> with(parties, joined.id(), joined));
        QuestEngine.teamChanged(player);
        return Result.OK;
    }

    /** Leaves the party. The next member becomes owner; the last member leaving disbands it. */
    public static Result leave(ServerPlayer player) {
        return remove(player.level().getServer(), player.getUUID());
    }

    /** Takes a possibly offline player out of their party, like {@link #leave} (admins). */
    public static Result remove(MinecraftServer server, UUID player) {
        Optional<Party> party = partyOf(server, player);
        if (party.isEmpty()) {
            return Result.NOT_IN_PARTY;
        }
        List<UUID> members = new ArrayList<>(party.get().members());
        members.remove(player);
        Party left = members.isEmpty() ? null : new Party(party.get().id(),
                party.get().owner().equals(player) ? members.getFirst() : party.get().owner(), members);
        Storage.PARTIES.update(server, parties -> with(parties, party.get().id(), left));
        INVITES.values().removeIf(id -> left == null && id.equals(party.get().id()));
        ServerPlayer online = server.getPlayerList().getPlayer(player);
        if (online != null) {
            QuestEngine.teamChanged(online);
        }
        return Result.OK;
    }

    public static void clearInvites() {
        INVITES.clear();
    }

    private static Map<UUID, Party> with(Map<UUID, Party> parties, UUID id, @Nullable Party party) {
        Map<UUID, Party> copy = new HashMap<>(parties);
        if (party == null) {
            copy.remove(id);
        } else {
            copy.put(id, party);
        }
        return Map.copyOf(copy);
    }
}
