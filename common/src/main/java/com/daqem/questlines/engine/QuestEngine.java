package com.daqem.questlines.engine;

import com.daqem.questlines.api.QuestlinesEvents;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.QuestTiming;
import com.daqem.questlines.book.objective.Objective;
import com.daqem.questlines.book.objective.ObjectiveKind;
import com.daqem.questlines.book.objective.StateTrigger;
import com.daqem.questlines.config.QuestlinesServerConfig;
import com.daqem.questlines.integration.arc.ObjectiveProgressReward;
import com.daqem.questlines.progress.PlayerQuestData;
import com.daqem.questlines.progress.ProgressStorage;
import com.daqem.questlines.progress.QuestProgress;
import com.daqem.questlines.progress.QuestState;
import com.daqem.questlines.progress.SharedProgress;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Server-side quest logic for playing: a player's effective progress, the tick and join lifecycle, and the progress a
 * player makes by playing. Every mutation goes through a {@link QuestUpdate}, which collects what changed and sends
 * the smallest packet that brings the client up to date when it is finished. {@link Progression} holds the rules for
 * what a change unlocks and completes. Other entry points live with their rules: {@link QuestRewards} and
 * {@link RewardInbox} for claims, {@link HandIns} for hand-in blocks, {@link AdminChanges} for changes made over a
 * player's head and {@link ArcHolderSync} for the Arc actions a player listens to. {@link StateChecks} and
 * {@link QuestTimers} do tick work, and {@link SharedSync} and {@link SharedHolders} handle team and server quests.
 */
public final class QuestEngine {

    private QuestEngine() {
    }

    // ------------------------------------------------------------------ data

    /**
     * The progress the player plays with: their record in world data (see {@link ProgressStorage}), or their sandbox
     * copy while they playtest (see {@link Playtest}). The result is a view that routes team and server scoped quests
     * to their shared holder (see {@link SharedProgress}); the stored record is not changed by asking.
     */
    public static PlayerQuestData data(ServerPlayer player) {
        Playtest.Sandbox sandbox = Playtest.sandbox(player);
        PlayerQuestData data = sandbox != null ? sandbox.data() : ProgressStorage.get(player);
        return data.routed(new SharedHolders(player, sandbox));
    }

    public static void clear() {
        QuestUpdate.clearShapes();
        StateChecks.clear();
        SharedSync.clear();
        BookIndex.clear();
        QuestTimers.clear();
        ObjectiveProgressReward.clearAll();
    }

    public static void forget(ServerPlayer player) {
        QuestTimers.forget(player.getUUID());
        SharedSync.forget(player.getUUID());
        QuestUpdate.forgetShape(player.getUUID());
        StateChecks.forget(player.getUUID());
        ObjectiveProgressReward.clearPlayer(player.getUUID());
    }

    // ------------------------------------------------------------- lifecycle

    /** Re-evaluates everything for a player and sends them the full book. Used on join, reload and admin changes. */
    public static void refresh(ServerPlayer player) {
        SharedSync.checkTeam(player);
        QuestBook book = QuestBook.get();
        PlayerQuestData data = data(player);
        data.migrateAliases(book);
        data.cleanUp();
        QuestUpdate update = QuestUpdate.refresh(player, book, data);
        // Quests can become completable without an event, e.g. a quest that has no required objectives left after a
        // book edit. Evaluating every active or progress_before_unlock quest catches that and any state objective.
        for (Quest quest : book.quests()) {
            Progression.checkConditionUnlock(update, quest, false);
            if (QuestStates.canProgress(book, data, quest)) {
                Progression.evaluateState(update, quest);
                Progression.checkCompletion(update, quest);
            }
            // A teammate may have completed a shared quest; automatic claims still go to every member.
            if (quest.scope().isShared() && QuestRewards.autoClaimDue(book, data, quest)) {
                QuestRewards.grant(update, quest, data.getOrCreate(quest.id()), Map.of());
            }
        }
        update.finish();
        QuestStatistics.seen(player, book, data);
    }

    /** Applies a team change right away (built-in parties) instead of at the player's next team check. */
    public static void teamChanged(ServerPlayer player) {
        if (SharedSync.checkTeam(player)) {
            SharedSync.refreshLater(player);
        }
    }

    /**
     * Records a server-side change that may affect {@link ObjectiveKind#STATE} objectives. Matching objectives are
     * re-evaluated within a few ticks, so changes reversed in the meantime cost one check.
     */
    public static void changed(ServerPlayer player, StateTrigger trigger) {
        StateChecks.changed(player, trigger);
    }

    public static void tick(ServerPlayer player) {
        int interval = Math.max(1, QuestlinesServerConfig.STATE_CHECK_INTERVAL.get());
        boolean poll = (player.tickCount + (player.getId() & 15)) % interval == 0;
        if (poll && SharedSync.checkTeam(player)) {
            SharedSync.refreshLater(player);
        }
        if (SharedSync.applyPending(player)) {
            return;
        }
        Set<StateTrigger> dirty = StateChecks.takeDirty(player);
        if (!poll && dirty == null) {
            return;
        }
        QuestBook book = QuestBook.get();
        PlayerQuestData data = data(player);
        StateChecks.Checks checks = new StateChecks.Checks(player, book, data);
        StateChecks.scan(book, data, poll, dirty, checks);
        if (poll) {
            long now = System.currentTimeMillis();
            long last = QuestTimers.swapLastCheck(player.getUUID(), now);
            for (Quest quest : BookIndex.of(book).timed()) {
                QuestTimers.check(checks.update(), quest, last, now);
            }
        }
        checks.finish();
    }

    /** Fails the player's active quests that list {@code trigger} in {@code fail_on}. */
    public static void fail(ServerPlayer player, QuestTiming.FailTrigger trigger) {
        QuestBook book = QuestBook.get();
        QuestUpdate update = null;
        long now = System.currentTimeMillis();
        for (Quest quest : BookIndex.of(book).timed()) {
            if (quest.timing().failsOn(trigger)) {
                if (update == null) {
                    update = new QuestUpdate(player, book, data(player));
                }
                QuestTimers.trigger(update, quest, trigger, now);
            }
        }
        if (update != null) {
            update.finish();
        }
    }

    /** Fails a quest because one of its {@code fail_on} Arc actions fired, if the quest is active. */
    public static void failByAction(ServerPlayer player, Identifier questId) {
        QuestBook book = QuestBook.get();
        Quest quest = book.quest(questId);
        if (quest == null || quest.timing().failActions().isEmpty()) {
            return;
        }
        QuestUpdate update = new QuestUpdate(player, book, data(player));
        if (QuestTimers.failIfActive(update, quest, System.currentTimeMillis())) {
            update.finish();
        }
    }

    // -------------------------------------------------------------- progress

    /**
     * Adds progress to one objective, up to its target, if the quest can progress and the objective is unlocked.
     * Listeners of {@link QuestlinesEvents#QUEST_PROGRESSING} can cancel it.
     *
     * @return how much was added, 0 when nothing changed
     */
    public static int addProgress(ServerPlayer player, Identifier questId, String objectiveId, int amount) {
        if (amount <= 0) {
            return 0;
        }
        ProgressTarget target = ProgressTarget.find(player, questId, objectiveId);
        if (target == null) {
            return 0;
        }
        int current = target.progress().count(objectiveId);
        int next = Math.min(target.objective().count(), current + amount);
        if (next <= current || QuestlinesEvents.QUEST_PROGRESSING.invoker()
                .onQuestProgressing(player, target.quest(), target.objective(), current, next).cancelsEvent()) {
            return 0;
        }
        target.apply(player, current, next);
        return next - current;
    }

    /** Accepts a quest in {@link QuestState#AVAILABLE} ({@code accept: manual}), moving it to {@link QuestState#ACTIVE}. */
    public static boolean accept(ServerPlayer player, Identifier questId) {
        QuestBook book = QuestBook.get();
        Quest quest = book.quest(questId);
        if (quest == null) {
            return false;
        }
        PlayerQuestData data = data(player);
        if (QuestStates.state(book, data, quest) != QuestState.AVAILABLE || data.isLocked(quest.id())) {
            return false;
        }
        QuestUpdate update = new QuestUpdate(player, book, data);
        update.beforeMutate(quest);
        List<Quest> excludedSiblings = Progression.excludedSiblings(update, quest);
        data.getOrCreate(quest.id()).setAccepted(true);
        update.stateChanged(quest);
        Progression.exclude(update, excludedSiblings);
        Progression.evaluateState(update, quest);
        Progression.checkDependentUnlocks(update, quest);
        for (Quest sibling : excludedSiblings) {
            Progression.checkDependentUnlocks(update, sibling);
        }
        Progression.checkCompletion(update, quest);
        update.finish();
        return true;
    }

    /** Handles the submit button of manual objectives (checkmarks and consumed items). */
    public static void submit(ServerPlayer player, Identifier questId, String objectiveId) {
        ProgressTarget target = ProgressTarget.find(player, questId, objectiveId);
        if (target == null || !target.objective().kind().isManual()) {
            return;
        }
        int current = target.progress().count(objectiveId);
        int added = takeSubmitted(player, target.quest(), target.objective(), current);
        if (added > 0) {
            target.apply(player, current, current + added);
        }
    }

    /**
     * An objective that can make progress now: its quest can progress and it is unlocked. {@code progress} is the
     * stored record, created if missing.
     */
    private record ProgressTarget(QuestBook book, PlayerQuestData data, Quest quest, Objective objective,
                                  QuestProgress progress) {

        static @Nullable ProgressTarget find(ServerPlayer player, Identifier questId, String objectiveId) {
            QuestBook book = QuestBook.get();
            Quest quest = book.quest(questId);
            if (quest == null) {
                return null;
            }
            int index = quest.indexOfObjective(objectiveId);
            PlayerQuestData data = QuestEngine.data(player);
            if (index < 0 || !QuestStates.canProgress(book, data, quest)) {
                return null;
            }
            QuestProgress progress = data.getOrCreate(quest.id());
            if (!QuestStates.isObjectiveUnlocked(quest, progress, index)) {
                return null;
            }
            return new ProgressTarget(book, data, quest, quest.objectives().get(index), progress);
        }

        /** Moves the objective's count from {@code from} to {@code to} and sends what that changed. */
        void apply(ServerPlayer player, int from, int to) {
            QuestUpdate update = new QuestUpdate(player, book, data);
            Progression.progress(update, quest, objective, progress, from, to);
            update.finish();
        }
    }

    /**
     * Takes what the player has towards a manual objective, up to what it misses, once listeners allow the progress.
     * Tells the player why when they have nothing to submit. Returns the amount taken.
     */
    private static int takeSubmitted(ServerPlayer player, Quest quest, Objective objective, int current) {
        int missing = objective.count() - current;
        if (missing <= 0) {
            return 0;
        }
        int added = objective.peekSubmit(player, missing);
        if (added <= 0) {
            Component why = objective.whyNothingSubmitted(player, missing);
            if (why != null) {
                player.sendSystemMessage(why);
            }
            return 0;
        }
        if (QuestlinesEvents.QUEST_PROGRESSING.invoker().onQuestProgressing(player, quest, objective, current, current + added).cancelsEvent()) {
            return 0;
        }
        return objective.consumeForSubmit(player, added);
    }

    public static void setPinned(ServerPlayer player, Identifier questId, boolean pinned) {
        QuestBook book = QuestBook.get();
        Quest quest = book.quest(questId);
        if (quest == null) {
            return;
        }
        PlayerQuestData data = data(player);
        QuestState state = QuestStates.state(book, data, quest);
        if (pinned && (state == QuestState.LOCKED || state == QuestState.EXCLUDED)) {
            return;
        }
        boolean changed = pinned ? data.pinned().add(questId) : data.pinned().remove(questId);
        if (changed) {
            QuestUpdate update = new QuestUpdate(player, book, data);
            update.changed(quest);
            update.finish();
        }
    }

    /** Sends the player their own full book again, after an admin view replaced it on their client. */
    public static void resync(ServerPlayer player) {
        QuestUpdate.forgetShape(player.getUUID());
        QuestUpdate update = QuestUpdate.resendBook(player, QuestBook.get(), data(player));
        update.finish();
    }
}
