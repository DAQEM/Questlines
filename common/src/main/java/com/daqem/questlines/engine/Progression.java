package com.daqem.questlines.engine;

import com.daqem.arc.api.player.ArcServerPlayer;
import com.daqem.questlines.Questlines;
import com.daqem.questlines.api.QuestlinesEvents;
import com.daqem.questlines.book.ClaimMode;
import com.daqem.questlines.book.ObjectiveOrder;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.objective.ConditionObjective;
import com.daqem.questlines.book.objective.EventObjective;
import com.daqem.questlines.book.objective.Objective;
import com.daqem.questlines.book.objective.ObjectiveKind;
import com.daqem.questlines.book.reward.Reward;
import com.daqem.questlines.integration.arc.PlayerActionData;
import com.daqem.questlines.integration.arc.QuestlinesArc;
import com.daqem.questlines.network.ClientboundNotifyPacket;
import com.daqem.questlines.progress.QuestProgress;
import com.daqem.questlines.progress.QuestState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * How a change to one quest ripples through a player's book inside a {@link QuestUpdate}: state objectives are
 * re-evaluated, quests whose objectives are done complete, exclusive siblings are shut out and dependents unlock.
 */
final class Progression {

    private Progression() {
    }

    // ---------------------------------------------------------------- objectives

    /**
     * Re-evaluates the quest's unlocked state objectives. Sequential quests repeat this while a pass changes
     * something, since finishing one objective unlocks the next.
     */
    static void evaluateState(QuestUpdate update, Quest quest) {
        boolean anyChanged = false;
        boolean passChanged;
        do {
            passChanged = false;
            List<Objective> objectives = quest.objectives();
            QuestProgress progress = update.data.get(quest.id());
            for (int i = 0; i < objectives.size(); i++) {
                Objective objective = objectives.get(i);
                if (objective.kind() != ObjectiveKind.STATE || !QuestStates.isObjectiveUnlocked(quest, progress, i)) {
                    continue;
                }
                int prev = progress.count(objective.id());
                int count = stateCount(update, quest, objective, prev);
                if (count < 0 || count == prev || QuestlinesEvents.QUEST_PROGRESSING.invoker()
                        .onQuestProgressing(update.player, quest, objective, prev, count).cancelsEvent()) {
                    continue;
                }
                if (!anyChanged) {
                    update.beforeMutate(quest);
                    anyChanged = true;
                }
                setCount(update, quest, objective, update.data.getOrCreate(quest.id()), prev, count);
                progress = update.data.get(quest.id());
                passChanged = true;
            }
        } while (passChanged && quest.objectivesOrder() == ObjectiveOrder.SEQUENTIAL);
        if (anyChanged) {
            checkDependentUnlocks(update, quest);
        }
    }

    /** The count a state objective has now, or -1 when it is left as it is. */
    private static int stateCount(QuestUpdate update, Quest quest, Objective objective, int prev) {
        if (objective.sticky() && prev >= objective.count()) {
            return -1;
        }
        int evaluated = objective.evaluate(update.player, update.book, update.data);
        if (evaluated < 0) {
            return -1;
        }
        int count = Math.min(objective.count(), evaluated);
        // Members of a shared quest each see their own state; keep the highest any of them reached.
        if (objective.sticky() || quest.scope().isShared()) {
            count = Math.max(prev, count);
        }
        return count;
    }

    /**
     * Adds progress the player made towards one objective, from {@code from} to {@code to}, and follows it through:
     * in a sequential quest a finished objective unlocks the next, dependents may unlock and the quest may complete.
     */
    static void progress(QuestUpdate update, Quest quest, Objective objective, QuestProgress progress, int from, int to) {
        update.beforeMutate(quest);
        setCount(update, quest, objective, progress, from, to);
        if (to >= objective.count() && quest.objectivesOrder() == ObjectiveOrder.SEQUENTIAL) {
            evaluateState(update, quest);
        }
        checkDependentUnlocks(update, quest);
        checkCompletion(update, quest);
    }

    /**
     * Sets an objective's count, after {@link QuestUpdate#beforeMutate}. Finishing an objective can change the Arc
     * actions the player listens for: an event objective's own action is no longer needed, and in a sequential quest
     * the next objective's action may be.
     */
    private static void setCount(QuestUpdate update, Quest quest, Objective objective, QuestProgress progress,
                                 int from, int to) {
        progress.setCount(objective.id(), to);
        contribute(update, quest, progress, to - from);
        update.changed(quest);
        if (from < objective.count() && to >= objective.count()
                && (objective instanceof EventObjective || quest.objectivesOrder() == ObjectiveOrder.SEQUENTIAL)) {
            update.actionsChanged();
        }
    }

    /** Records a player's share of a team or server quest's progress, for leaderboards and contributor rewards. */
    static void contribute(QuestUpdate update, Quest quest, QuestProgress progress, int amount) {
        if (amount > 0 && quest.scope().isShared()) {
            progress.addContribution(update.player.getUUID(), amount);
        }
    }

    // ---------------------------------------------------------------- completion

    /** Completes the quest if it is active and its required objectives are done. */
    static void checkCompletion(QuestUpdate update, Quest quest) {
        if (update.data.isLocked(quest.id()) || QuestStates.state(update.book, update.data, quest) != QuestState.ACTIVE) {
            return;
        }
        if (QuestStates.objectivesDone(quest, update.data.get(quest.id()))) {
            complete(update, quest);
        }
    }

    /**
     * Sets every objective of the quest to its target count and completes it. Listeners are asked first, so a
     * cancelled completion changes nothing. The counts set here do not fire {@link QuestlinesEvents#QUEST_PROGRESSING}.
     */
    static boolean forceComplete(QuestUpdate update, Quest quest) {
        if (cancelled(update, quest)) {
            return false;
        }
        update.beforeMutate(quest);
        QuestProgress progress = update.data.getOrCreate(quest.id());
        for (Objective objective : quest.objectives()) {
            progress.setCount(objective.id(), objective.count());
        }
        markCompleted(update, quest);
        return true;
    }

    /** Completes the quest unless a listener cancels it (see {@link #markCompleted}). Returns whether it completed. */
    static boolean complete(QuestUpdate update, Quest quest) {
        if (cancelled(update, quest)) {
            return false;
        }
        markCompleted(update, quest);
        return true;
    }

    private static boolean cancelled(QuestUpdate update, Quest quest) {
        return QuestlinesEvents.QUEST_COMPLETING.invoker().onQuestCompleting(update.player, quest).cancelsEvent();
    }

    /**
     * Marks the quest completed: runs its {@code on_complete} actions, grants automatically claimed rewards and
     * unlocks what it unlocks.
     */
    private static void markCompleted(QuestUpdate update, Quest quest) {
        update.beforeMutate(quest);
        List<Quest> excludedSiblings = excludedSiblings(update, quest);
        QuestProgress progress = update.data.getOrCreate(quest.id());
        progress.setCompletedAt(System.currentTimeMillis());
        progress.setCompletions(progress.completions() + 1);
        QuestStatistics.completed(update.player, quest, progress.completions());
        update.stateChanged(quest);
        exclude(update, excludedSiblings);
        if (!Playtest.active(update.player)) {
            runOnComplete(update.player, quest);
            sendCompletionAction(update.player, quest);
        }
        if (quest.claim() != ClaimMode.AUTO_SILENT) {
            update.notify(quest, ClientboundNotifyPacket.Kind.COMPLETED);
        }
        QuestlinesEvents.QUEST_COMPLETED.invoker().onQuestCompleted(update.player, quest);
        if (quest.claim().isAutomatic() && !quest.hasChoiceReward()) {
            QuestRewards.grant(update, quest, progress, Map.of());
        }
        checkDependentUnlocks(update, quest);
        for (Quest sibling : excludedSiblings) {
            checkDependentUnlocks(update, sibling);
        }
    }

    private static void runOnComplete(ServerPlayer player, Quest quest) {
        for (Reward action : quest.onComplete()) {
            try {
                action.grant(player);
            } catch (RuntimeException e) {
                Questlines.API.LOGGER.error("Failed to run on_complete action {} of quest {} for {}",
                        action.type(), quest.id(), player.getName().getString(), e);
            }
        }
    }

    /** Fires Arc's quest completion action, for Arc actions that react to completed quests. */
    private static void sendCompletionAction(ServerPlayer player, Quest quest) {
        if (player instanceof ArcServerPlayer arcPlayer) {
            PlayerActionData.builder(arcPlayer, QuestlinesArc.ON_QUEST_COMPLETE)
                    .withData(QuestlinesArc.QUEST_ID, quest.id())
                    .build()
                    .sendToAction();
        }
    }

    // ---------------------------------------------------------------- exclusive groups

    /**
     * The unfinished quests of {@code quest}'s exclusive group that starting it shuts out, snapshotted before the
     * change.
     */
    static List<Quest> excludedSiblings(QuestUpdate update, Quest quest) {
        if (quest.exclusiveGroup() == null) {
            return List.of();
        }
        List<Quest> excluded = new ArrayList<>();
        for (Quest sibling : update.book.questsInExclusiveGroup(quest.exclusiveGroup())) {
            if (!sibling.id().equals(quest.id()) && !update.data.get(sibling.id()).isCompleted()) {
                update.beforeMutate(sibling);
                excluded.add(sibling);
            }
        }
        return excluded;
    }

    /** Unpins shut out siblings and marks them changed. */
    static void exclude(QuestUpdate update, List<Quest> siblings) {
        for (Quest sibling : siblings) {
            update.data.pinned().remove(sibling.id());
            update.changed(sibling);
        }
    }

    // ---------------------------------------------------------------- unlocks

    /** Unlocks the dependents of {@code quest} that its change unlocked, meeting their conditions if they hold. */
    static void checkDependentUnlocks(QuestUpdate update, Quest quest) {
        for (Identifier dependentId : update.book.dependentsAffectedBy(quest)) {
            if (update.wasUnlockedBefore(dependentId)) {
                continue;
            }
            Quest dependent = update.book.quest(dependentId);
            if (dependent == null || update.data.get(dependentId).isCompleted()) {
                continue;
            }
            meetConditions(update, dependent);
            if (QuestStates.isUnlocked(update.book, update.data, dependent) && update.markUnlocked(dependentId)) {
                update.stateChanged();
                announceUnlock(update, dependent);
                startUnlocked(update, dependent);
            }
        }
    }

    /** Records a dependent's unlock conditions as met when its graph requirements are and the conditions hold. */
    private static void meetConditions(QuestUpdate update, Quest dependent) {
        if (!dependent.conditions().isEmpty() && !update.data.isConditionsMet(dependent.id())
                && QuestStates.areGraphRequirementsMet(update.book, update.data, dependent)
                && ConditionObjective.areMet(update.player, dependent.conditions())) {
            update.data.conditionsMet().add(dependent.id());
        }
    }

    /**
     * Unlocks a quest whose graph requirements are met once its unlock conditions hold, during an open window.
     * {@code notify} tells listeners and the player.
     */
    static void checkConditionUnlock(QuestUpdate update, Quest quest, boolean notify) {
        if (quest.conditions().isEmpty() || update.data.isConditionsMet(quest.id())
                || update.data.isForceUnlocked(quest.id()) || update.data.get(quest.id()).isCompleted()) {
            return;
        }
        if (!QuestStates.areGraphRequirementsMet(update.book, update.data, quest)
                || !quest.timing().isOpen(System.currentTimeMillis())) {
            return;
        }
        if (!ConditionObjective.areMet(update.player, quest.conditions())) {
            return;
        }
        update.data.conditionsMet().add(quest.id());
        update.stateChanged(quest);
        if (notify) {
            announceUnlock(update, quest);
        }
        startUnlocked(update, quest);
    }

    /** A quest's availability window just opened: announce the unlock and check its state objectives. */
    static void windowOpened(QuestUpdate update, Quest quest) {
        update.stateChanged();
        if (update.data.get(quest.id()).isCompleted() || !QuestStates.isUnlocked(update.book, update.data, quest)) {
            return;
        }
        update.changed(quest);
        announceUnlock(update, quest);
        startUnlocked(update, quest);
    }

    /** Tells listeners and the player that the quest unlocked. */
    static void announceUnlock(QuestUpdate update, Quest quest) {
        QuestlinesEvents.QUEST_UNLOCKED.invoker().onQuestUnlocked(update.player, quest);
        update.notify(quest, ClientboundNotifyPacket.Kind.UNLOCKED);
    }

    /** Checks a quest that just unlocked: its state objectives, and whether they already complete it. */
    static void startUnlocked(QuestUpdate update, Quest quest) {
        if (QuestStates.canProgress(update.book, update.data, quest)) {
            evaluateState(update, quest);
        }
        checkCompletion(update, quest);
    }
}
