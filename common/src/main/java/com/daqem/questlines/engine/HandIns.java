package com.daqem.questlines.engine;

import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.objective.HandIn;
import com.daqem.questlines.book.objective.Objective;
import com.daqem.questlines.book.objective.ObjectiveKind;
import com.daqem.questlines.progress.PlayerQuestData;
import com.daqem.questlines.progress.QuestProgress;
import com.daqem.questlines.progress.QuestState;
import net.minecraft.server.level.ServerPlayer;

/**
 * Resources handed in for a player by a block such as the Submission Station, spread over the player's
 * {@link ObjectiveKind#HAND_IN} objectives that take them.
 */
public final class HandIns {

    private HandIns() {
    }

    /**
     * Hands in a resource for a player from a block such as the Submission Station. The amount is spread over the
     * player's hand-in objectives that take the resource (quests that can make progress, in book order), each up to
     * what it still misses.
     *
     * @param shared   only team and server scoped quests (a station bound to a team), not the player's own quests
     * @param simulate count what would be taken without changing progress
     * @return how much was taken (items, or millibuckets of fluid)
     */
    public static int handIn(ServerPlayer player, HandIn resource, int amount, boolean shared, boolean simulate) {
        if (amount <= 0) {
            return 0;
        }
        QuestBook book = QuestBook.get();
        PlayerQuestData data = QuestEngine.data(player);
        int taken = 0;
        for (Quest quest : book.quests()) {
            if (taken >= amount) {
                break;
            }
            if ((shared && !quest.scope().isShared()) || !QuestStates.canProgress(book, data, quest)) {
                continue;
            }
            taken += handInTo(player, book, data, quest, resource, amount - taken, simulate);
        }
        return taken;
    }

    /** Hands in up to {@code wanted} of the resource to one quest's objectives, in order. Returns how much was taken. */
    private static int handInTo(ServerPlayer player, QuestBook book, PlayerQuestData data, Quest quest, HandIn resource,
                                int wanted, boolean simulate) {
        if (simulate) {
            boolean completes = QuestStates.state(book, data, quest) == QuestState.ACTIVE;
            return simulate(quest, data.get(quest.id()).copy(), resource, wanted, completes);
        }
        QuestProgress progress = data.get(quest.id());
        int taken = 0;
        for (int index = 0; index < quest.objectives().size() && taken < wanted; index++) {
            int take = room(quest, progress, index, resource, wanted - taken);
            if (take > 0) {
                // Progress events can cancel the change; only what was really counted is taken.
                taken += QuestEngine.addProgress(player, quest.id(), quest.objectives().get(index).id(), take);
                progress = data.get(quest.id());
                if (!QuestStates.canProgress(book, data, quest)) {
                    break;
                }
            }
        }
        return taken;
    }

    /**
     * What a hand-in of up to {@code wanted} would take from one quest, counted on {@code progress}, a copy the caller
     * gives up. Like the real hand-in, a filled objective of a sequential quest unlocks the next one, and with
     * {@code completes} (the quest is active) the hand-in stops once the quest's objectives are done, as the quest
     * then completes.
     */
    static int simulate(Quest quest, QuestProgress progress, HandIn resource, int wanted, boolean completes) {
        int taken = 0;
        for (int index = 0; index < quest.objectives().size() && taken < wanted; index++) {
            int take = room(quest, progress, index, resource, wanted - taken);
            if (take > 0) {
                String objective = quest.objectives().get(index).id();
                progress.setCount(objective, progress.count(objective) + take);
                taken += take;
                if (completes && QuestStates.objectivesDone(quest, progress)) {
                    break;
                }
            }
        }
        return taken;
    }

    /** How much of the resource the objective at {@code index} takes, up to {@code wanted}: 0 unless it is an unlocked hand-in for it. */
    private static int room(Quest quest, QuestProgress progress, int index, HandIn resource, int wanted) {
        Objective objective = quest.objectives().get(index);
        if (objective.kind() != ObjectiveKind.HAND_IN || !objective.acceptsHandIn(resource)
                || !QuestStates.isObjectiveUnlocked(quest, progress, index)) {
            return 0;
        }
        return Math.max(0, Math.min(objective.count() - progress.count(objective.id()), wanted));
    }
}
