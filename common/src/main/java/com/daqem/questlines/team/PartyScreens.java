package com.daqem.questlines.team;

import com.daqem.knot.Knot;
import com.daqem.questlines.Questlines;
import com.daqem.questlines.api.QuestlinesPermissions;
import com.daqem.questlines.engine.QuestEngine;
import com.daqem.questlines.engine.TeamTransitions;
import com.daqem.questlines.network.ClientboundPartyPacket;
import com.daqem.questlines.network.ServerboundPartyPacket;
import com.daqem.questlines.network.view.PartyView;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Server side of the party screen in the quest book: runs its actions and sends what it shows. Seeing the screen needs
 * {@link QuestlinesPermissions#PARTY_LIST}; each action also needs the node of the matching {@code /questlines party}
 * subcommand (see {@link #permission}).
 */
public final class PartyScreens {

    private PartyScreens() {
    }

    public static void handle(ServerPlayer player, ServerboundPartyPacket.Action action, @Nullable UUID target) {
        if (!QuestlinesPermissions.PARTY_LIST.check(player)) {
            return;
        }
        if (!permission(action).check(player)) {
            send(player, false, text("party_no_permission", "You may not do that"));
            return;
        }
        MinecraftServer server = player.level().getServer();
        Component status = null;
        switch (action) {
            case REFRESH -> {
            }
            case CREATE -> status = result(Parties.create(player), "party_created", "Created a party");
            case INVITE -> {
                ServerPlayer invited = target == null ? null : server.getPlayerList().getPlayer(target);
                if (invited == null) {
                    status = text("party_offline", "That player is not online");
                } else {
                    Parties.Result result = Parties.invite(player, invited);
                    status = result(result, "party_invite_sent", "Invited %s", invited.getName().getString());
                    if (result == Parties.Result.OK) {
                        String name = player.getName().getString();
                        invited.sendSystemMessage(text("party_invited_screen",
                                "%s invited you to their party. Open the Party page of your quest book to see what joining changes, or use /questlines party join %s",
                                name, name));
                    }
                }
            }
            case JOIN -> status = result(Parties.joinInvited(player), "party_joined", "Joined the party");
            case DECLINE -> status = Parties.decline(player) ? text("party_declined", "Declined the invite") : null;
            case LEAVE -> status = result(Parties.leave(player), "party_left", "Left the party");
        }
        if (action == ServerboundPartyPacket.Action.CREATE || action == ServerboundPartyPacket.Action.JOIN
                || action == ServerboundPartyPacket.Action.LEAVE) {
            // Team quests now use a different holder.
            QuestEngine.refresh(player);
        }
        send(player, false, status);
    }

    /** The node an action of the screen needs, the same as its {@code /questlines party} subcommand. */
    public static QuestlinesPermissions.Node permission(ServerboundPartyPacket.Action action) {
        return switch (action) {
            case REFRESH -> QuestlinesPermissions.PARTY_LIST;
            case CREATE -> QuestlinesPermissions.PARTY_CREATE;
            case INVITE -> QuestlinesPermissions.PARTY_INVITE;
            case JOIN, DECLINE -> QuestlinesPermissions.PARTY_JOIN;
            case LEAVE -> QuestlinesPermissions.PARTY_LEAVE;
        };
    }

    /** Sends the party screen's contents; with {@code open} the client opens the screen. */
    public static void send(ServerPlayer player, boolean open, @Nullable Component status) {
        Knot.NETWORKING.sendToPlayer(player, new ClientboundPartyPacket(view(player, status), open));
    }

    private static Component result(Parties.Result result, String key, String fallback, Object... args) {
        return switch (result) {
            case OK -> text(key, fallback, args);
            case ALREADY_IN_PARTY -> text("party_already", "Already in a party; leave it first");
            case NOT_IN_PARTY -> text("party_none", "You are not in a party");
            case NOT_INVITED -> text("party_not_invited", "You have no invite to that party");
            case SELF -> text("party_self", "You cannot invite yourself");
        };
    }

    private static Component text(String key, String fallback, Object... args) {
        return Component.translatableWithFallback(Questlines.MOD_ID + ".command." + key, fallback, args);
    }

    public static PartyView view(ServerPlayer player, @Nullable Component status) {
        MinecraftServer server = player.level().getServer();
        Optional<Parties.Party> party = Parties.partyOf(server, player.getUUID());
        List<PartyView.Member> members = new ArrayList<>();
        party.ifPresent(p -> p.members().forEach(id -> members.add(new PartyView.Member(id, Teams.name(server, id),
                id.equals(p.owner()), server.getPlayerList().getPlayer(id) != null))));
        List<PartyView.Member> invitable = new ArrayList<>();
        if (party.isPresent()) {
            for (ServerPlayer other : server.getPlayerList().getPlayers()) {
                if (other != player && Parties.partyOf(server, other.getUUID()).isEmpty()) {
                    invitable.add(new PartyView.Member(other.getUUID(), other.getName().getString(), false, true));
                }
            }
        }
        Optional<PartyView.Invite> invite = Optional.empty();
        if (party.isEmpty()) {
            invite = Parties.invite(server, player.getUUID()).map(p -> new PartyView.Invite(Teams.name(server, p.owner()),
                    p.members().size(), Teams.partiesUsed() ? changes(TeamTransitions.previewJoin(player, Parties.teamId(p))) : List.of()));
        }
        List<PartyView.Change> leave = party.isPresent() && Teams.partiesUsed()
                ? changes(TeamTransitions.previewLeave(player)) : List.of();
        return new PartyView(Teams.partiesUsed(), Objects.requireNonNullElse(Teams.team(player), ""), members, invitable,
                invite, leave, TeamTransitions.joinPolicy().name().toLowerCase(Locale.ROOT),
                TeamTransitions.leavePolicy().name().toLowerCase(Locale.ROOT), Optional.ofNullable(status));
    }

    private static List<PartyView.Change> changes(List<TeamTransitions.Change> changes) {
        return changes.stream().map(change -> new PartyView.Change(change.quest(), change.before(), change.after())).toList();
    }
}
