package com.daqem.questlines.engine;

import com.daqem.questlines.api.QuestlinesEvents;
import com.daqem.questlines.book.ObjectiveOrder;
import com.daqem.questlines.book.ProgressScope;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.objective.Objective;
import com.daqem.questlines.integration.arc.ObjectiveProgressReward;
import com.daqem.questlines.progress.PlayerQuestData;
import com.daqem.questlines.progress.QuestProgress;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * Changes made over a player's head rather than by playing: admin commands and screens, the API, and rewards that
 * unlock or complete quests. They skip the usual requirements but still run through the same {@link Progression}.
 */
public final class AdminChanges {

    private AdminChanges() {
    }

    /** Force-unlocks a locked quest for a player, bypassing its {@code requires} list. Returns whether it unlocked. */
    public static boolean forceUnlock(ServerPlayer player, Identifier questId) {
        QuestBook book = QuestBook.get();
        Quest quest = book.quest(questId);
        if (quest == null) {
            return false;
        }
        QuestUpdate update = new QuestUpdate(player, book, QuestEngine.data(player));
        if (!forceUnlock(update, quest)) {
            return false;
        }
        update.finish();
        return true;
    }

    /** The change of {@link #forceUnlock(ServerPlayer, Identifier)}, collected in {@code update} without sending it. */
    static boolean forceUnlock(QuestUpdate update, Quest quest) {
        if (QuestStates.isUnlocked(update.book, update.data, quest)) {
            return false;
        }
        update.data.forceUnlocked().add(quest.id());
        update.stateChanged(quest);
        Progression.announceUnlock(update, quest);
        Progression.startUnlocked(update, quest);
        return true;
    }

    /**
     * Locks or unlocks a quest's progress for a player, or all of the player's quests when {@code questId} is null.
     * Unlocking re-checks the quest at once, so progress made meanwhile (items held, stats) counts again.
     *
     * @return whether anything changed
     */
    public static boolean setLocked(ServerPlayer player, @Nullable Identifier questId, boolean locked) {
        boolean changed = setLocked(QuestBook.get(), QuestEngine.data(player), questId, locked);
        if (changed) {
            // A full refresh rebuilds the Arc holder without the locked objectives, or re-evaluates unlocked ones.
            QuestEngine.refresh(player);
        }
        return changed;
    }

    /** The change of {@link #setLocked(ServerPlayer, Identifier, boolean)} to {@code data}, without the refresh. */
    static boolean setLocked(QuestBook book, PlayerQuestData data, @Nullable Identifier questId, boolean locked) {
        if (questId == null) {
            boolean changed = data.progressLocked() != locked;
            data.setProgressLocked(locked);
            return changed;
        }
        if (book.quest(questId) == null) {
            return false;
        }
        return locked ? data.locked().add(questId) : data.locked().remove(questId);
    }

    /**
     * Sets an objective's progress directly to {@code value} (clamped to {@code [0, objective.count()]}). Completes or
     * un-completes the quest if doing so crosses its completion threshold. Returns whether anything changed: false
     * for an unknown quest or objective, an unchanged count or a cancelled {@code QUEST_PROGRESSING}.
     */
    public static boolean setProgress(ServerPlayer player, Identifier questId, String objectiveId, int value) {
        QuestUpdate update = new QuestUpdate(player, QuestBook.get(), QuestEngine.data(player));
        if (!setProgress(update, questId, objectiveId, value)) {
            return false;
        }
        update.finish();
        return true;
    }

    /**
     * The change of {@link #setProgress(ServerPlayer, Identifier, String, int)}, collected in {@code update} without
     * sending it.
     */
    static boolean setProgress(QuestUpdate update, Identifier questId, String objectiveId, int value) {
        Quest quest = update.book.quest(questId);
        if (quest == null) {
            return false;
        }
        Objective objective = quest.objective(objectiveId);
        if (objective == null) {
            return false;
        }
        QuestProgress progress = update.data.getOrCreate(questId);
        int clamped = Math.clamp(value, 0, objective.count());
        int previous = progress.count(objectiveId);
        boolean wasCompleted = progress.isCompleted();
        if (previous == clamped && (!wasCompleted || QuestStates.objectivesDone(quest, progress))) {
            return false;
        }
        if (previous != clamped && QuestlinesEvents.QUEST_PROGRESSING.invoker()
                .onQuestProgressing(update.player, quest, objective, previous, clamped).cancelsEvent()) {
            return false;
        }
        // Lowering a count can lock dependents again, which no unlock check reports.
        update.reshapeFully();
        update.beforeMutate(quest);
        progress.setCount(objectiveId, clamped);
        update.changed(quest);
        update.actionsChanged();
        settleCount(update, quest, objective, progress, clamped, wasCompleted);
        return true;
    }

    /**
     * Brings a quest in line with an objective count set directly: un-completes it when its objectives are no longer
     * done, completes it when they now are, and otherwise checks what the new count unlocks.
     */
    private static void settleCount(QuestUpdate update, Quest quest, Objective objective, QuestProgress progress,
                                    int count, boolean wasCompleted) {
        if (wasCompleted && !QuestStates.objectivesDone(quest, progress)) {
            progress.setCompletedAt(0L);
            progress.setClaimed(false);
            update.stateChanged();
        } else if (!wasCompleted && QuestStates.objectivesDone(quest, progress)) {
            Progression.complete(update, quest);
        } else {
            if (count >= objective.count() && quest.objectivesOrder() == ObjectiveOrder.SEQUENTIAL) {
                Progression.evaluateState(update, quest);
                Progression.checkCompletion(update, quest);
            }
            Progression.checkDependentUnlocks(update, quest);
        }
    }

    /**
     * Completes a quest regardless of its state, filling its objectives. Returns false, changing nothing, when the
     * quest does not exist, is already completed or a {@code QUEST_COMPLETING} listener cancelled the completion.
     */
    public static boolean forceComplete(ServerPlayer player, Identifier questId) {
        QuestBook book = QuestBook.get();
        Quest quest = book.quest(questId);
        PlayerQuestData data = QuestEngine.data(player);
        if (quest == null || data.get(questId).isCompleted()) {
            return false;
        }
        QuestUpdate update = new QuestUpdate(player, book, data);
        if (!Progression.forceComplete(update, quest)) {
            return false;
        }
        update.finish();
        return true;
    }

    /** Force-completes every quest in the given questline. Returns the number of newly completed quests. */
    public static int completeQuestline(ServerPlayer player, Identifier questlineId) {
        QuestBook book = QuestBook.get();
        if (book.questline(questlineId) == null) {
            return 0;
        }
        return completeEach(player, book, book.questsIn(questlineId));
    }

    /** Force-completes every quest in the book. Returns the number of newly completed quests. */
    public static int completeAll(ServerPlayer player) {
        QuestBook book = QuestBook.get();
        return completeEach(player, book, book.quests());
    }

    /** Force-completes each unfinished quest of {@code quests} in one update. Returns how many completed. */
    private static int completeEach(ServerPlayer player, QuestBook book, Collection<Quest> quests) {
        QuestUpdate update = new QuestUpdate(player, book, QuestEngine.data(player));
        int completed = completeEach(update, quests);
        if (completed > 0) {
            update.finish();
        }
        return completed;
    }

    /** Force-completes each unfinished quest of {@code quests} into {@code update}, without sending it. */
    static int completeEach(QuestUpdate update, Collection<Quest> quests) {
        int completed = 0;
        for (Quest quest : quests) {
            if (!update.data.get(quest.id()).isCompleted() && Progression.forceComplete(update, quest)) {
                completed++;
            }
        }
        return completed;
    }

    /** Resets a quest's progress for the player. Returns whether the quest had any progress to reset. */
    public static boolean reset(ServerPlayer player, Identifier questId) {
        Quest quest = QuestBook.get().quest(questId);
        if (quest == null) {
            return false;
        }
        PlayerQuestData data = QuestEngine.data(player);
        QuestStatistics.beforeReset(player, data, List.of(quest));
        boolean had = data.reset(questId);
        ObjectiveProgressReward.clearQuest(player.getUUID(), questId);
        if (!had) {
            return false;
        }
        QuestlinesEvents.QUEST_RESET.invoker().onQuestReset(player, quest);
        if (quest.scope().isShared()) {
            SharedSync.notifySharers(player, quest.scope() == ProgressScope.SERVER, true, Set.of());
        }
        QuestEngine.refresh(player);
        return true;
    }

    /** Resets every quest in the given questline. Returns the number of quests that had progress to reset. */
    public static int resetQuestline(ServerPlayer player, Identifier questlineId) {
        QuestBook book = QuestBook.get();
        if (book.questline(questlineId) == null) {
            return 0;
        }
        PlayerQuestData data = QuestEngine.data(player);
        List<Quest> quests = book.questsIn(questlineId);
        QuestStatistics.beforeReset(player, data, quests);
        int reset = 0;
        for (Quest quest : quests) {
            if (data.reset(quest.id())) {
                reset++;
            }
            ObjectiveProgressReward.clearQuest(player.getUUID(), quest.id());
            QuestlinesEvents.QUEST_RESET.invoker().onQuestReset(player, quest);
        }
        if (quests.stream().anyMatch(quest -> quest.scope().isShared())) {
            SharedSync.notifySharers(player, true, true, Set.of());
        }
        QuestEngine.refresh(player);
        return reset;
    }

    /** Resets all of the player's progress, including their share of team and server quests. */
    public static void resetAll(ServerPlayer player) {
        QuestBook book = QuestBook.get();
        PlayerQuestData data = QuestEngine.data(player);
        QuestStatistics.beforeReset(player, data, book.quests());
        data.resetAll(book.quests().stream().filter(quest -> quest.scope().isShared()).map(Quest::id).toList());
        SharedSync.notifySharers(player, true, true, Set.of());
        ObjectiveProgressReward.clearPlayer(player.getUUID());
        QuestlinesEvents.QUEST_RESET.invoker().onQuestReset(player, null);
        QuestEngine.refresh(player);
    }
}
