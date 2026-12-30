package com.daqem.questlines.engine;

import com.daqem.questlines.api.QuestlinesEvents;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestTiming;
import com.daqem.questlines.progress.QuestProgress;
import com.daqem.questlines.progress.QuestState;

import java.time.ZoneId;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Time limits and repeats ({@link QuestTiming}). Checked on the state check interval; real (wall clock) time, so
 * daily and weekly resets follow the server's time zone and keep running while players are offline.
 */
final class QuestTimers {

    /** Daily and weekly resets happen at midnight in the server's time zone. */
    static final ZoneId ZONE = ZoneId.systemDefault();

    /** When each online player's timers were last checked, to notice availability windows opening or closing. */
    private static final Map<UUID, Long> LAST_CHECK = new ConcurrentHashMap<>();

    private QuestTimers() {
    }

    /** The previous check for a player, or {@code now} on the first one, and records {@code now} as the latest. */
    static long swapLastCheck(UUID player, long now) {
        Long last = LAST_CHECK.put(player, now);
        return last == null ? now : last;
    }

    static void forget(UUID player) {
        LAST_CHECK.remove(player);
    }

    static void clear() {
        LAST_CHECK.clear();
    }

    /**
     * Handles availability windows, starts the clock of active timed quests, fails expired ones and restarts
     * repeating quests that are due. {@code last} is the previous check, so a window boundary is handled once.
     */
    static void check(QuestUpdate update, Quest quest, long last, long now) {
        QuestTiming timing = quest.timing();
        if (timing.windowed()) {
            long until = timing.availableUntil();
            if (until > 0 && now >= until) {
                QuestProgress progress = update.data.get(quest.id());
                if (progress.isStarted() && !progress.isCompleted() && !progress.isFailed()) {
                    fail(update, quest, now);
                    return;
                }
            }
            // Scheduled windows only lock and unlock the quest; its progress waits for the next window.
            boolean open = timing.isOpen(now, ZONE);
            boolean wasOpen = last == now ? open : timing.isOpen(last, ZONE);
            if (wasOpen && !open) {
                update.stateChanged();
            } else if (!wasOpen && open) {
                Progression.windowOpened(update, quest);
            }
        }
        QuestState state = QuestStates.state(update.book, update.data, quest);
        if (timing.timed() && state == QuestState.ACTIVE) {
            QuestProgress progress = update.data.getOrCreate(quest.id());
            if (progress.startedAt() == 0) {
                update.beforeMutate(quest);
                progress.setStartedAt(now);
                update.changed(quest);
            } else if (now - progress.startedAt() >= timing.timeLimitMillis()) {
                fail(update, quest, now);
                return;
            }
        }
        if (timing.repeats() && (state == QuestState.CLAIMED || state == QuestState.FAILED)) {
            QuestProgress progress = update.data.get(quest.id());
            long finished = state == QuestState.FAILED ? progress.failedAt() : progress.completedAt();
            if (timing.canRepeat(progress.completions()) && now >= timing.nextReset(finished, ZONE)) {
                update.beforeMutate(quest);
                update.data.getOrCreate(quest.id()).restart();
                update.stateChanged(quest);
                QuestlinesEvents.QUEST_REPEATED.invoker().onQuestRepeated(update.player, quest, progress.completions());
            }
        }
    }

    /** Fails an active quest because of a {@code fail_on} trigger. */
    static void trigger(QuestUpdate update, Quest quest, QuestTiming.FailTrigger trigger, long now) {
        if (quest.timing().failsOn(trigger)) {
            failIfActive(update, quest, now);
        }
    }

    /** Fails a quest if it is active, for {@code fail_on} triggers and Arc actions. Returns whether it failed. */
    static boolean failIfActive(QuestUpdate update, Quest quest, long now) {
        if (QuestStates.state(update.book, update.data, quest) != QuestState.ACTIVE) {
            return false;
        }
        fail(update, quest, now);
        return true;
    }

    private static void fail(QuestUpdate update, Quest quest, long now) {
        update.beforeMutate(quest);
        update.data.getOrCreate(quest.id()).setFailedAt(now);
        update.stateChanged(quest);
        QuestlinesEvents.QUEST_FAILED.invoker().onQuestFailed(update.player, quest);
    }
}
