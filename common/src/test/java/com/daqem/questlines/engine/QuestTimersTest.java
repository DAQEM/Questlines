package com.daqem.questlines.engine;

import com.daqem.questlines.api.QuestlinesEvents;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.QuestTiming;
import com.daqem.questlines.book.QuestTiming.Repeat;
import com.daqem.questlines.network.ClientboundNotifyPacket;
import com.daqem.questlines.progress.PlayerQuestData;
import com.daqem.questlines.progress.QuestProgress;
import com.daqem.questlines.progress.QuestState;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static com.daqem.questlines.support.TestQuests.book;
import static com.daqem.questlines.support.TestQuests.quest;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link QuestTimers} on updates without a player: time limits, availability windows, repeats and fail triggers. */
class QuestTimersTest {

    private static final long MINUTE = 60_000L;

    private final PlayerQuestData data = new PlayerQuestData();
    private final List<Identifier> failed = new ArrayList<>();
    private final List<Integer> repeated = new ArrayList<>();
    private final QuestlinesEvents.QuestFailed failListener = (player, quest) -> failed.add(quest.id());
    private final QuestlinesEvents.QuestRepeated repeatListener = (player, quest, completions) -> repeated.add(completions);

    @BeforeEach
    void listen() {
        QuestlinesEvents.QUEST_FAILED.register(failListener);
        QuestlinesEvents.QUEST_REPEATED.register(repeatListener);
    }

    @AfterEach
    void stopListening() {
        QuestlinesEvents.QUEST_FAILED.unregister(failListener);
        QuestlinesEvents.QUEST_REPEATED.unregister(repeatListener);
    }

    private QuestUpdate update(QuestBook book) {
        return new QuestUpdate(null, book, data);
    }

    @Test
    void swapLastCheckReturnsThePreviousCheck() {
        UUID player = UUID.randomUUID();
        assertEquals(100, QuestTimers.swapLastCheck(player, 100), "The first check has no previous one");
        assertEquals(100, QuestTimers.swapLastCheck(player, 250));
        assertEquals(250, QuestTimers.swapLastCheck(player, 300));
        QuestTimers.forget(player);
        assertEquals(400, QuestTimers.swapLastCheck(player, 400));
        QuestTimers.clear();
        assertEquals(500, QuestTimers.swapLastCheck(player, 500));
        QuestTimers.forget(player);
    }

    @Test
    void aTimeLimitStartsWhenTheQuestIsActiveAndFailsItWhenItRunsOut() {
        Quest timed = quest("timed").objective("o", 1, false).timing(new QuestTiming(Repeat.NONE, 0, 0, 10 * MINUTE)).build();
        QuestBook book = book(timed);

        QuestUpdate start = update(book);
        QuestTimers.check(start, timed, 1_000, 1_000);
        assertEquals(1_000, data.get(timed.id()).startedAt());
        assertTrue(start.changed.contains(timed.id()));

        QuestUpdate early = update(book);
        QuestTimers.check(early, timed, 1_000, 1_000 + 10 * MINUTE - 1);
        assertFalse(data.get(timed.id()).isFailed());
        assertTrue(early.changed.isEmpty());

        QuestUpdate late = update(book);
        QuestTimers.check(late, timed, 1_000, 1_000 + 10 * MINUTE);
        assertEquals(1_000 + 10 * MINUTE, data.get(timed.id()).failedAt());
        assertEquals(QuestState.FAILED, QuestStates.state(book, data, timed));
        assertTrue(late.resendsBook());
        assertTrue(late.rebuildsActions());
        assertEquals(List.of(timed.id()), failed);
    }

    @Test
    void aStartedQuestFailsWhenItsWindowEnds() {
        long until = 50_000;
        Quest event = quest("event").objective("o", 2, false)
                .timing(new QuestTiming(Repeat.NONE, 0, 0, 0, 0, until, Set.of())).build();
        QuestBook book = book(event);
        data.getOrCreate(event.id()).setCount("o", 1);

        QuestTimers.check(update(book), event, until - 1, until);
        assertTrue(data.get(event.id()).isFailed());
        assertEquals(List.of(event.id()), failed);
    }

    @Test
    void anUnstartedQuestOnlyLocksWhenItsWindowCloses() {
        long until = 50_000;
        Quest event = quest("event").objective("o", 2, false)
                .timing(new QuestTiming(Repeat.NONE, 0, 0, 0, 0, until, Set.of())).build();
        QuestUpdate update = update(book(event));
        QuestTimers.check(update, event, until - 1, until);
        assertFalse(data.get(event.id()).isFailed());
        assertTrue(update.resendsBook(), "The client must see the quest lock");
        assertTrue(failed.isEmpty());
    }

    @Test
    void anOpeningWindowAnnouncesTheQuest() {
        long now = System.currentTimeMillis();
        Quest event = quest("event").objective("o", 1, false)
                .timing(new QuestTiming(Repeat.NONE, 0, 0, 0, now - MINUTE, now + 60 * MINUTE, Set.of())).build();
        QuestUpdate update = update(book(event));
        QuestTimers.check(update, event, now - 2 * MINUTE, now);
        assertTrue(update.resendsBook());
        assertEquals(List.of(ClientboundNotifyPacket.Kind.UNLOCKED),
                update.notifications.stream().map(ClientboundNotifyPacket::kind).toList());

        QuestUpdate again = update(book(event));
        QuestTimers.check(again, event, now, now + 1);
        assertTrue(again.notifications.isEmpty(), "A window boundary is handled once");
    }

    @Test
    void aCooldownRestartsAClaimedQuestWhenDue() {
        Quest daily = quest("daily").objective("o", 1, false)
                .timing(new QuestTiming(Repeat.COOLDOWN, 5 * MINUTE, 0, 0)).build();
        QuestBook book = book(daily);
        QuestProgress progress = data.getOrCreate(daily.id());
        progress.setCount("o", 1);
        progress.setCompletedAt(1_000);
        progress.setCompletions(1);

        QuestTimers.check(update(book), daily, 1_000, 1_000 + 5 * MINUTE - 1);
        assertTrue(data.get(daily.id()).isCompleted(), "Not due yet");

        QuestUpdate update = update(book);
        QuestTimers.check(update, daily, 1_000, 1_000 + 5 * MINUTE);
        QuestProgress restarted = data.get(daily.id());
        assertFalse(restarted.isCompleted());
        assertEquals(0, restarted.count("o"));
        assertEquals(1, restarted.completions(), "The completion count survives the restart");
        assertTrue(update.resendsBook());
        assertEquals(List.of(1), repeated);
    }

    @Test
    void anUnclaimedOrMaxedOutQuestDoesNotRepeat() {
        Quest rewarded = quest("rewarded").objective("o", 1, false).reward()
                .timing(new QuestTiming(Repeat.COOLDOWN, MINUTE, 0, 0)).build();
        Quest maxed = quest("maxed").objective("o", 1, false)
                .timing(new QuestTiming(Repeat.COOLDOWN, MINUTE, 2, 0)).build();
        QuestBook book = book(rewarded, maxed);
        data.getOrCreate(rewarded.id()).setCompletedAt(1L);
        data.getOrCreate(rewarded.id()).setCompletions(1);
        data.getOrCreate(maxed.id()).setCompletedAt(1L);
        data.getOrCreate(maxed.id()).setCompletions(2);

        QuestTimers.check(update(book), rewarded, 1, 10 * MINUTE);
        QuestTimers.check(update(book), maxed, 1, 10 * MINUTE);
        assertTrue(data.get(rewarded.id()).isCompleted(), "Rewards are claimed before a quest starts over");
        assertTrue(data.get(maxed.id()).isCompleted(), "max_completions reached");
        assertTrue(repeated.isEmpty());
    }

    @Test
    void aFailedRepeatingQuestStartsOverFromItsFailure() {
        Quest retry = quest("retry").objective("o", 1, false)
                .timing(new QuestTiming(Repeat.COOLDOWN, MINUTE, 0, 0)).build();
        data.getOrCreate(retry.id()).setFailedAt(5_000);
        QuestTimers.check(update(book(retry)), retry, 5_000, 5_000 + MINUTE);
        assertFalse(data.get(retry.id()).isFailed());
    }

    @Test
    void failTriggersOnlyFailActiveQuestsThatListenToThem() {
        Quest deadly = quest("deadly").objective("o", 1, false)
                .timing(new QuestTiming(Repeat.NONE, 0, 0, 0, 0, 0, Set.of(QuestTiming.FailTrigger.DEATH))).build();
        Quest locked = quest("locked").requires("deadly").objective("o", 1, false)
                .timing(new QuestTiming(Repeat.NONE, 0, 0, 0, 0, 0, Set.of(QuestTiming.FailTrigger.DEATH))).build();
        QuestBook book = book(deadly, locked);

        QuestTimers.trigger(update(book), deadly, QuestTiming.FailTrigger.LOGOUT, 10);
        assertFalse(data.get(deadly.id()).isFailed());

        QuestTimers.trigger(update(book), locked, QuestTiming.FailTrigger.DEATH, 10);
        assertFalse(data.get(locked.id()).isFailed(), "Only active quests fail");

        QuestTimers.trigger(update(book), deadly, QuestTiming.FailTrigger.DEATH, 10);
        assertEquals(10, data.get(deadly.id()).failedAt());
        assertFalse(QuestTimers.failIfActive(update(book), deadly, 20), "Already failed");
        assertEquals(List.of(deadly.id()), failed);
    }
}
