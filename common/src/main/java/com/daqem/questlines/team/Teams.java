package com.daqem.questlines.team;

import com.daqem.questlines.Questlines;
import com.daqem.questlines.api.TeamProvider;
import com.daqem.questlines.book.ProgressScope;
import com.daqem.questlines.config.QuestlinesServerConfig;
import com.daqem.questlines.progress.ProgressStorage;
import com.daqem.questlines.progress.SharedProgress;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.scores.PlayerTeam;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * Registered {@link TeamProvider}s and the holder keys of shared quest progress.
 */
public final class Teams {

    /** Config value that asks every provider in registration order. */
    public static final String AUTO = "auto";
    /** Config value that turns teams off, so team quests use each player's own progress. */
    public static final String NONE = "none";

    private static final Map<String, TeamProvider> PROVIDERS = new LinkedHashMap<>();

    static {
        register("party", Parties.PROVIDER);
        register("scoreboard", new TeamProvider() {
            @Override
            public @Nullable String team(ServerPlayer player) {
                PlayerTeam team = player.getTeam();
                return team == null ? null : team.getName();
            }

            @Override
            public Lookup offlineTeam(MinecraftServer server, NameAndId player) {
                PlayerTeam team = server.getScoreboard().getPlayersTeam(player.name());
                return Lookup.of(team == null ? null : team.getName());
            }
        });
    }

    private Teams() {
    }

    /**
     * Registers a provider under a lowercase name.
     *
     * @throws IllegalStateException when a provider with that name is already registered
     */
    public static synchronized void register(String name, TeamProvider provider) {
        String key = name.toLowerCase(Locale.ROOT);
        if (PROVIDERS.putIfAbsent(key, Objects.requireNonNull(provider)) != null) {
            throw new IllegalStateException("The team provider '" + key + "' is already registered");
        }
    }

    public static synchronized List<String> names() {
        return List.copyOf(PROVIDERS.keySet());
    }

    /** Whether the built-in parties decide teams under the current config ({@code auto} or {@code party}). */
    public static boolean partiesUsed() {
        String mode = QuestlinesServerConfig.TEAM_PROVIDER.get().toLowerCase(Locale.ROOT);
        return mode.equals(AUTO) || mode.equals("party");
    }

    /**
     * The player's team as {@code <provider>:<id>}, or {@code null} without one. A provider that throws is not skipped:
     * the next provider's answer, or none, would look like the player left their team and run the leave policy on their
     * progress. The failure goes to the caller instead, unlike {@link #offlineTeam}, which can answer "unknown".
     */
    public static @Nullable String team(ServerPlayer player) {
        String mode = QuestlinesServerConfig.TEAM_PROVIDER.get().toLowerCase(Locale.ROOT);
        if (mode.equals(NONE)) {
            return null;
        }
        List<Map.Entry<String, TeamProvider>> providers;
        synchronized (Teams.class) {
            providers = new ArrayList<>(PROVIDERS.entrySet());
        }
        for (Map.Entry<String, TeamProvider> entry : providers) {
            if (mode.equals(AUTO) || mode.equals(entry.getKey())) {
                String team = entry.getValue().team(player);
                if (team != null) {
                    return entry.getKey() + ":" + team;
                }
            }
        }
        return null;
    }

    /**
     * The team of a possibly offline player as {@link #team} would report it, asked of the providers without the
     * player online: {@code team} is {@code <provider>:<id>} or {@code null} for no team when {@code known}; otherwise
     * {@code unknownProvider} names the first provider that cannot tell for offline players.
     */
    public record OfflineTeam(boolean known, @Nullable String team, @Nullable String unknownProvider) {
        public static final OfflineTeam NO_TEAM = new OfflineTeam(true, null, null);
    }

    /** {@link OfflineTeam} of a player who may be offline. Read-only. */
    public static OfflineTeam offlineTeam(MinecraftServer server, NameAndId player) {
        List<Map.Entry<String, TeamProvider>> providers;
        synchronized (Teams.class) {
            providers = new ArrayList<>(PROVIDERS.entrySet());
        }
        return offlineTeam(QuestlinesServerConfig.TEAM_PROVIDER.get(), providers, server, player);
    }

    /**
     * {@link #offlineTeam(MinecraftServer, NameAndId)} for a config mode and providers in registration order. In
     * {@code auto} mode a provider that cannot tell makes the answer unknown unless an earlier provider found a team,
     * since {@link #team} would have used the first provider with a team. A provider that throws is logged and cannot
     * tell.
     */
    static OfflineTeam offlineTeam(String configMode, List<Map.Entry<String, TeamProvider>> providers,
                                   MinecraftServer server, NameAndId player) {
        String mode = configMode.toLowerCase(Locale.ROOT);
        if (mode.equals(NONE)) {
            return OfflineTeam.NO_TEAM;
        }
        for (Map.Entry<String, TeamProvider> entry : providers) {
            if (!mode.equals(AUTO) && !mode.equals(entry.getKey())) {
                continue;
            }
            TeamProvider.Lookup lookup;
            try {
                lookup = entry.getValue().offlineTeam(server, player);
            } catch (RuntimeException e) {
                Questlines.API.LOGGER.warn("Team provider {} failed to look up the team of {}", entry.getKey(), player.name(), e);
                lookup = TeamProvider.Lookup.UNKNOWN;
            }
            if (lookup == null || !lookup.known()) {
                return new OfflineTeam(false, null, entry.getKey());
            }
            if (lookup.team() != null) {
                return new OfflineTeam(true, entry.getKey() + ":" + lookup.team(), null);
            }
        }
        return OfflineTeam.NO_TEAM;
    }

    /**
     * The team whose shared progress the player's team quests use: the team the join and leave policies last ran
     * for. It only differs from {@link #team} until the next team check, so progress made in that moment is never
     * mixed up between the player's own and the team's records. Before a player's first check it is their live team.
     */
    public static @Nullable String linkedTeam(ServerPlayer player) {
        String recorded = ProgressStorage.get(player).team();
        if (recorded == null) {
            return team(player);
        }
        return recorded.isEmpty() ? null : recorded;
    }

    /** A player's name for team and leaderboard lists: online name, else the server's name cache, else a short id. */
    public static String name(MinecraftServer server, UUID player) {
        ServerPlayer online = server.getPlayerList().getPlayer(player);
        if (online != null) {
            return online.getName().getString();
        }
        return server.services().nameToIdCache().get(player).map(NameAndId::name)
                .orElse(player.toString().substring(0, 8));
    }

    /**
     * A team id for admin views: built-in parties as {@code party:<owner name>}, other teams as their
     * provider-prefixed id. Empty for an empty id.
     */
    public static String label(MinecraftServer server, String team) {
        if (team.startsWith("party:")) {
            try {
                UUID id = UUID.fromString(team.substring("party:".length()));
                return Parties.byId(server, id).map(party -> "party:" + name(server, party.owner())).orElse(team);
            } catch (IllegalArgumentException e) {
                return team;
            }
        }
        return team;
    }

    /** The holder key of a shared quest for a player, or {@code null} when the player owns the progress. */
    public static @Nullable String holderKey(ProgressScope scope, ServerPlayer player) {
        return switch (scope) {
            case PLAYER -> null;
            case SERVER -> SharedProgress.SERVER;
            case TEAM -> {
                String team = linkedTeam(player);
                yield team == null ? null : SharedProgress.teamKey(team);
            }
        };
    }
}
