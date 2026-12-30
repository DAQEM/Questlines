package com.daqem.questlines.engine;

import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.progress.SharedProgress;
import com.daqem.questlines.team.Teams;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Keeps the players who share team and server quests in step. A change one player makes is queued for the others
 * and sent on their next tick: the progress of the changed quests, or a full refresh when unlocks or completions
 * changed or their team did.
 */
final class SharedSync {

    /** Players whose team or server quests were changed by someone else and need a full refresh on their next tick. */
    private static final Set<UUID> PENDING_REFRESH = new HashSet<>();
    /** Shared quests whose progress someone else changed, sent to these players on their next tick. */
    private static final Map<UUID, Set<Identifier>> PENDING_SYNC = new HashMap<>();

    private SharedSync() {
    }

    static void forget(UUID player) {
        PENDING_REFRESH.remove(player);
        PENDING_SYNC.remove(player);
    }

    static void clear() {
        PENDING_REFRESH.clear();
        PENDING_SYNC.clear();
    }

    /** Has the player refreshed on their next tick. */
    static void refreshLater(ServerPlayer player) {
        PENDING_REFRESH.add(player.getUUID());
    }

    /**
     * Checks the player's team: when it changed since the last check, applies the join and leave policies and has the
     * members of both teams refreshed. Returns whether the team changed.
     */
    static boolean checkTeam(ServerPlayer player) {
        String previous = TeamTransitions.applyTeamChange(player);
        if (previous == null) {
            return false;
        }
        MinecraftServer server = player.level().getServer();
        String current = Teams.team(player);
        for (ServerPlayer other : server.getPlayerList().getPlayers()) {
            String team = other == player ? null : Teams.team(other);
            if (team != null && (team.equals(previous) || team.equals(current))) {
                PENDING_REFRESH.add(other.getUUID());
            }
        }
        return true;
    }

    /**
     * Saves shared progress and tells the other online players who share a holder with {@code player}: a full refresh
     * when unlocks or completions changed, otherwise just the progress of {@code quests}. With {@code everyone} all
     * online players are told, for server quests and admin changes.
     */
    static void notifySharers(ServerPlayer player, boolean everyone, boolean structure, Set<Identifier> quests) {
        MinecraftServer server = player.level().getServer();
        if (server == null || Playtest.active(player)) {
            return;
        }
        SharedProgress.markDirty(server);
        String team = everyone ? null : Teams.linkedTeam(player);
        if (!everyone && team == null) {
            return;
        }
        for (ServerPlayer other : server.getPlayerList().getPlayers()) {
            if (other != player && (everyone || team.equals(Teams.linkedTeam(other)))) {
                if (structure) {
                    PENDING_REFRESH.add(other.getUUID());
                } else {
                    PENDING_SYNC.computeIfAbsent(other.getUUID(), id -> new LinkedHashSet<>()).addAll(quests);
                }
            }
        }
    }

    /**
     * Sends the player what others changed since their last tick. Returns true when that was a full refresh, which
     * also re-checked everything else.
     */
    static boolean applyPending(ServerPlayer player) {
        if (!PENDING_REFRESH.isEmpty() && PENDING_REFRESH.remove(player.getUUID())) {
            PENDING_SYNC.remove(player.getUUID());
            QuestEngine.refresh(player);
            return true;
        }
        Set<Identifier> synced = PENDING_SYNC.isEmpty() ? null : PENDING_SYNC.remove(player.getUUID());
        if (synced != null) {
            QuestBook book = QuestBook.get();
            QuestUpdate update = new QuestUpdate(player, book, QuestEngine.data(player));
            update.relayed();
            // A teammate's change was checked against their own unlocks, not this player's: rebuild the whole shape.
            update.reshapeFully();
            for (Identifier id : synced) {
                Quest quest = book.quest(id);
                if (quest != null) {
                    update.changed(quest);
                }
            }
            update.finish();
        }
        return false;
    }
}
