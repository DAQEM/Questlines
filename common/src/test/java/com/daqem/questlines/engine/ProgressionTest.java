package com.daqem.questlines.engine;

import com.daqem.questlines.api.QuestlinesEvents;
import com.daqem.questlines.book.ClaimMode;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.objective.StateTrigger;
import com.daqem.questlines.config.QuestlinesServerConfig;
import com.daqem.questlines.network.ClientboundNotifyPacket;
import com.daqem.questlines.progress.PlayerQuestData;
import com.daqem.questlines.progress.QuestProgress;
import com.daqem.questlines.progress.QuestState;
import com.daqem.questlines.support.TestQuests.TestStateObjective;
import com.daqem.knot.events.EventResult;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static com.daqem.questlines.support.TestQuests.book;
import static com.daqem.questlines.support.TestQuests.quest;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * How {@link Progression} ripples a change through a player's book. Updates run without a player and with stats
 * collection off, so no world data is needed; the quests here are personal and have no {@code on_complete} actions.
 */
class ProgressionTest {

    private final PlayerQuestData data = new PlayerQuestData();
    private final List<Identifier> unlockedEvents = new ArrayList<>();
    private final QuestlinesEvents.QuestUnlocked unlockListener = (player, quest) -> unlockedEvents.add(quest.id());
    private boolean collectStats;

    @BeforeEach
    void setUp() {
        collectStats = QuestlinesServerConfig.COLLECT_STATS.get();
        QuestlinesServerConfig.COLLECT_STATS.set(false);
        QuestlinesEvents.QUEST_UNLOCKED.register(unlockListener);
    }

    @AfterEach
    void tearDown() {
        QuestlinesEvents.QUEST_UNLOCKED.unregister(unlockListener);
        QuestlinesServerConfig.COLLECT_STATS.set(collectStats);
    }

    private QuestUpdate update(QuestBook book) {
        return new QuestUpdate(null, book, data);
    }

    private static List<ClientboundNotifyPacket.Kind> kinds(QuestUpdate update, Quest quest) {
        return update.notifications.stream().filter(n -> n.quest().equals(quest.id())).map(ClientboundNotifyPacket::kind).toList();
    }

    @Test
    void completingAQuestUnlocksItsDependents() {
        Quest a = quest("a").objective("o", 1, false).build();
        Quest b = quest("b").requires("a").objective("o", 1, false).build();
        QuestBook book = book(a, b);
        QuestUpdate update = update(book);

        assertTrue(Progression.complete(update, a));

        assertTrue(data.get(a.id()).isCompleted());
        assertEquals(1, data.get(a.id()).completions());
        assertEquals(QuestState.ACTIVE, QuestStates.state(book, data, b));
        assertTrue(update.resendsBook());
        assertTrue(update.rebuildsActions());
        assertTrue(update.changed.contains(a.id()));
        assertEquals(List.of(ClientboundNotifyPacket.Kind.COMPLETED), kinds(update, a));
        assertEquals(List.of(ClientboundNotifyPacket.Kind.UNLOCKED), kinds(update, b));
        assertEquals(List.of(b.id()), unlockedEvents);
        assertFalse(update.markUnlocked(b.id()), "The unlock was recorded on the update");
    }

    @Test
    void aDependentThatWasAlreadyUnlockedIsNotAnnouncedAgain() {
        Quest a = quest("a").objective("o", 1, false).build();
        Quest other = quest("other").build();
        Quest either = quest("either").requires("a", "other").any().objective("o", 1, false).build();
        QuestBook book = book(a, other, either);
        data.getOrCreate(other.id()).setCompletedAt(1L);

        QuestUpdate update = update(book);
        Progression.complete(update, a);
        assertTrue(kinds(update, either).isEmpty());
        assertTrue(unlockedEvents.isEmpty());
    }

    @Test
    void aCancelledCompletionChangesNothing() {
        Quest a = quest("a").objective("o", 1, false).build();
        QuestlinesEvents.QuestCompleting blocker = (player, quest) -> EventResult.INTERRUPT_FALSE;
        QuestlinesEvents.QUEST_COMPLETING.register(blocker);
        try {
            QuestUpdate update = update(book(a));
            assertFalse(Progression.complete(update, a));
            assertFalse(data.get(a.id()).isCompleted());
            assertTrue(update.notifications.isEmpty());
            assertFalse(update.resendsBook());
        } finally {
            QuestlinesEvents.QUEST_COMPLETING.unregister(blocker);
        }
    }

    @Test
    void silentAutomaticClaimsGrantWithoutAToast() {
        Quest silent = quest("silent").claim(ClaimMode.AUTO_SILENT).reward().build();
        Quest manual = quest("manual").reward().build();
        QuestBook book = book(silent, manual);
        QuestUpdate update = update(book);

        Progression.complete(update, silent);
        Progression.complete(update, manual);

        assertTrue(kinds(update, silent).isEmpty());
        assertTrue(data.get(silent.id()).isClaimed(), "An automatic claim grants the rewards on completion");
        assertEquals(QuestState.CLAIMED, QuestStates.state(book, data, silent));
        assertEquals(List.of(ClientboundNotifyPacket.Kind.COMPLETED), kinds(update, manual));
        assertEquals(QuestState.COMPLETED, QuestStates.state(book, data, manual), "Manual claims wait for the player");
    }

    @Test
    void completingAQuestShutsOutItsExclusiveSiblings() {
        Quest left = quest("left").exclusiveGroup("path").objective("o", 1, false).build();
        Quest right = quest("right").exclusiveGroup("path").objective("o", 1, false).build();
        Quest middle = quest("middle").exclusiveGroup("path").objective("o", 1, false).build();
        QuestBook book = book(left, right, middle);
        data.getOrCreate(middle.id()).setCompletedAt(1L);
        data.pinned().add(right.id());

        QuestUpdate update = update(book);
        assertEquals(List.of(right), Progression.excludedSiblings(update, left),
                "Completed siblings are not shut out, and the quest does not exclude itself");

        Progression.complete(update, left);
        assertEquals(QuestState.EXCLUDED, QuestStates.state(book, data, right));
        assertFalse(data.pinned().contains(right.id()), "An excluded quest is unpinned");
        assertTrue(update.changed.contains(right.id()));
    }

    @Test
    void questsWithoutAnExclusiveGroupExcludeNothing() {
        Quest a = quest("a").build();
        assertTrue(Progression.excludedSiblings(update(book(a)), a).isEmpty());
    }

    @Test
    void forceCompleteFillsEveryObjective() {
        Quest a = quest("a").objective("logs", 16, false).objective("bonus", 3, true).build();
        QuestUpdate update = update(book(a));
        assertTrue(Progression.forceComplete(update, a));
        assertEquals(16, data.get(a.id()).count("logs"));
        assertEquals(3, data.get(a.id()).count("bonus"));
        assertTrue(data.get(a.id()).isCompleted());
    }

    @Test
    void checkCompletionOnlyCompletesActiveQuestsWithTheirObjectivesDone() {
        Quest a = quest("a").objective("o", 2, false).build();
        Quest locked = quest("locked").requires("a").objective("o", 1, false).build();
        QuestBook book = book(a, locked);

        data.getOrCreate(a.id()).setCount("o", 1);
        Progression.checkCompletion(update(book), a);
        assertFalse(data.get(a.id()).isCompleted(), "One objective is still open");

        data.getOrCreate(locked.id()).setCount("o", 1);
        Progression.checkCompletion(update(book), locked);
        assertFalse(data.get(locked.id()).isCompleted(), "A locked quest does not complete");

        data.locked().add(a.id());
        data.getOrCreate(a.id()).setCount("o", 2);
        Progression.checkCompletion(update(book), a);
        assertFalse(data.get(a.id()).isCompleted(), "An admin lock freezes the quest");

        data.locked().remove(a.id());
        Progression.checkCompletion(update(book), a);
        assertTrue(data.get(a.id()).isCompleted());
    }

    @Test
    void stateObjectivesFollowTheirEvaluatedCount() {
        TestStateObjective level = new TestStateObjective("level", 5, false, StateTrigger.EXPERIENCE).value(3);
        Quest a = quest("a").objective(level).objective("other", 1, false).build();
        QuestBook book = book(a);

        QuestUpdate update = update(book);
        Progression.evaluateState(update, a);
        assertEquals(3, data.get(a.id()).count("level"));
        assertTrue(update.changed.contains(a.id()));

        level.value(9);
        Progression.evaluateState(update(book), a);
        assertEquals(5, data.get(a.id()).count("level"), "The count is capped at the target");

        level.value(1);
        Progression.evaluateState(update(book), a);
        assertEquals(1, data.get(a.id()).count("level"), "A non-sticky objective drops with its condition");

        level.value(-1);
        QuestUpdate unchanged = update(book);
        Progression.evaluateState(unchanged, a);
        assertEquals(1, data.get(a.id()).count("level"), "-1 leaves the count alone");
        assertTrue(unchanged.changed.isEmpty());
    }

    @Test
    void stickyStateObjectivesKeepTheirBestCount() {
        TestStateObjective visited = new TestStateObjective("visited", 4, true).value(2);
        Quest a = quest("a").objective(visited).objective("other", 1, false).build();
        QuestBook book = book(a);
        Progression.evaluateState(update(book), a);
        visited.value(0);
        Progression.evaluateState(update(book), a);
        assertEquals(2, data.get(a.id()).count("visited"));
    }

    @Test
    void sequentialStateObjectivesAdvanceInOnePass() {
        TestStateObjective first = new TestStateObjective("first", 1, true).value(1);
        TestStateObjective second = new TestStateObjective("second", 1, true).value(1);
        Quest a = quest("a").sequential().objective(first).objective(second).objective("last", 1, false).build();
        QuestUpdate update = update(book(a));
        Progression.evaluateState(update, a);
        assertEquals(1, data.get(a.id()).count("first"));
        assertEquals(1, data.get(a.id()).count("second"), "Finishing the first objective unlocked the second");
        assertTrue(update.rebuildsActions(), "The next sequential objective needs its Arc actions");
    }

    @Test
    void aCancelledProgressEventKeepsTheOldCount() {
        TestStateObjective have = new TestStateObjective("have", 3, true).value(3);
        Quest a = quest("a").objective(have).build();
        QuestlinesEvents.QuestProgressing blocker = (player, quest, objective, previous, next) -> EventResult.INTERRUPT_FALSE;
        QuestlinesEvents.QUEST_PROGRESSING.register(blocker);
        try {
            Progression.evaluateState(update(book(a)), a);
            assertEquals(0, data.get(a.id()).count("have"));
        } finally {
            QuestlinesEvents.QUEST_PROGRESSING.unregister(blocker);
        }
    }

    @Test
    void startUnlockedCompletesAQuestWhoseStateIsAlreadyMet() {
        Quest a = quest("a").objective("o", 1, false).build();
        Quest b = quest("b").requires("a").objective(new TestStateObjective("have", 1, true).value(1)).build();
        QuestBook book = book(a, b);
        QuestUpdate update = update(book);
        Progression.complete(update, a);
        assertTrue(data.get(b.id()).isCompleted(), "b unlocked, found its state objective done and completed");
        assertEquals(List.of(ClientboundNotifyPacket.Kind.UNLOCKED, ClientboundNotifyPacket.Kind.COMPLETED), kinds(update, b));
    }

    @Test
    void anOpeningWindowAnnouncesUnlockedQuestsOnly() {
        Quest open = quest("open").objective("o", 1, false).build();
        Quest done = quest("done").objective("o", 1, false).build();
        Quest locked = quest("locked").requires("done_never").objective("o", 1, false).build();
        QuestBook book = book(open, done, locked);
        data.getOrCreate(done.id()).setCompletedAt(1L);

        QuestUpdate update = update(book);
        Progression.windowOpened(update, open);
        Progression.windowOpened(update, done);
        Progression.windowOpened(update, locked);

        assertTrue(update.resendsBook());
        assertEquals(List.of(ClientboundNotifyPacket.Kind.UNLOCKED), kinds(update, open));
        assertTrue(kinds(update, done).isEmpty());
        assertTrue(kinds(update, locked).isEmpty());
        assertEquals(List.of(open.id()), unlockedEvents);
    }

    @Test
    void aCancelledForceCompletionLeavesTheCountsAlone() {
        Quest a = quest("a").objective("o", 3, false).build();
        data.getOrCreate(a.id()).setCount("o", 1);
        QuestlinesEvents.QuestCompleting blocker = (player, quest) -> EventResult.INTERRUPT_FALSE;
        QuestlinesEvents.QUEST_COMPLETING.register(blocker);
        try {
            QuestUpdate update = update(book(a));
            assertFalse(Progression.forceComplete(update, a));
            assertEquals(1, data.get(a.id()).count("o"), "Listeners are asked before the counts are filled");
            assertTrue(update.changed.isEmpty());
        } finally {
            QuestlinesEvents.QUEST_COMPLETING.unregister(blocker);
        }
    }

    @Test
    void theCompletedEventFiresOnceTheQuestIsCompleted() {
        Quest a = quest("a").objective("o", 3, false).build();
        List<Boolean> completedWhenFired = new ArrayList<>();
        QuestlinesEvents.QuestCompleted listener = (player, quest) -> completedWhenFired.add(data.get(quest.id()).isCompleted());
        QuestlinesEvents.QUEST_COMPLETED.register(listener);
        try {
            assertTrue(Progression.forceComplete(update(book(a)), a));
            assertEquals(3, data.get(a.id()).count("o"));
            assertEquals(List.of(true), completedWhenFired);
        } finally {
            QuestlinesEvents.QUEST_COMPLETED.unregister(listener);
        }
    }

    @Test
    void progressThatFinishesASequentialObjectiveMovesOnToTheNext() {
        TestStateObjective held = new TestStateObjective("held", 1, true).value(1);
        Quest a = quest("a").sequential().objective("first", 2, false).objective(held).build();
        QuestProgress progress = data.getOrCreate(a.id());

        QuestUpdate partly = update(book(a));
        Progression.progress(partly, a, a.objectives().get(0), progress, 0, 1);
        assertFalse(partly.rebuildsActions(), "An unfinished objective keeps the same actions");
        assertEquals(0, data.get(a.id()).count("held"), "The next objective is still locked");

        QuestUpdate finished = update(book(a));
        Progression.progress(finished, a, a.objectives().get(0), progress, 1, 2);
        assertTrue(finished.rebuildsActions(), "The next sequential objective may need its Arc actions");
        assertEquals(1, data.get(a.id()).count("held"));
        assertTrue(data.get(a.id()).isCompleted());
    }
}
