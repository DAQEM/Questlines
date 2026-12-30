package com.daqem.questlines.engine;

import com.daqem.knot.events.EventResult;
import com.daqem.questlines.api.QuestlinesEvents;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.config.QuestlinesServerConfig;
import com.daqem.questlines.network.ClientboundNotifyPacket;
import com.daqem.questlines.progress.PlayerQuestData;
import com.daqem.questlines.progress.QuestProgress;
import com.daqem.questlines.progress.QuestState;
import com.daqem.questlines.support.TestQuests.TestStateObjective;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static com.daqem.questlines.support.TestQuests.book;
import static com.daqem.questlines.support.TestQuests.id;
import static com.daqem.questlines.support.TestQuests.quest;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The changes {@link AdminChanges} makes over a player's head. Each runs into an update without a player, so nothing is
 * sent and no world data is needed; the public methods only add the player's data, sending and the refresh. Resets
 * are left to the in-game tests: they clear Arc rewards, statistics and shared holders that need a server.
 */
class AdminChangesTest {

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

    // ------------------------------------------------------------------ forceUnlock

    @Test
    void forceUnlockOpensALockedQuestAndAnnouncesIt() {
        Quest a = quest("a").objective("o", 1, false).build();
        Quest b = quest("b").requires("a").objective("o", 1, false).build();
        QuestBook book = book(a, b);
        assertEquals(QuestState.LOCKED, QuestStates.state(book, data, b));

        QuestUpdate update = update(book);
        assertTrue(AdminChanges.forceUnlock(update, b));

        assertEquals(QuestState.ACTIVE, QuestStates.state(book, data, b));
        assertEquals(Set.of(b.id()), data.forceUnlocked());
        assertFalse(data.get(a.id()).isCompleted(), "The requirement itself is left alone");
        assertTrue(update.resendsBook());
        assertTrue(update.changed.contains(b.id()));
        assertEquals(List.of(ClientboundNotifyPacket.Kind.UNLOCKED), kinds(update, b));
        assertEquals(List.of(b.id()), unlockedEvents);
    }

    @Test
    void forceUnlockRefusesAQuestThatIsAlreadyOpen() {
        Quest a = quest("a").objective("o", 1, false).build();
        QuestUpdate update = update(book(a));

        assertFalse(AdminChanges.forceUnlock(update, a));

        assertTrue(data.forceUnlocked().isEmpty());
        assertFalse(update.resendsBook());
        assertTrue(update.notifications.isEmpty());
        assertTrue(unlockedEvents.isEmpty());
    }

    @Test
    void forceUnlockCompletesAQuestWhoseStateIsAlreadyMet() {
        Quest a = quest("a").objective("o", 1, false).build();
        Quest b = quest("b").requires("a").objective(new TestStateObjective("have", 1, true).value(1)).build();
        QuestUpdate update = update(book(a, b));

        assertTrue(AdminChanges.forceUnlock(update, b));

        assertTrue(data.get(b.id()).isCompleted());
        assertEquals(List.of(ClientboundNotifyPacket.Kind.UNLOCKED, ClientboundNotifyPacket.Kind.COMPLETED), kinds(update, b));
    }

    // ------------------------------------------------------------------ setLocked

    @Test
    void lockingAllProgressReportsOnlyRealChanges() {
        QuestBook book = book(quest("a").build());

        assertTrue(AdminChanges.setLocked(book, data, null, true));
        assertTrue(data.progressLocked());
        assertFalse(AdminChanges.setLocked(book, data, null, true), "Already locked");
        assertTrue(data.progressLocked());

        assertTrue(AdminChanges.setLocked(book, data, null, false));
        assertFalse(data.progressLocked());
        assertFalse(AdminChanges.setLocked(book, data, null, false));
        assertTrue(data.locked().isEmpty(), "Locking everything does not list single quests");
    }

    @Test
    void lockingOneQuestTracksItAndRefusesUnknownQuests() {
        Quest a = quest("a").build();
        QuestBook book = book(a);

        assertTrue(AdminChanges.setLocked(book, data, a.id(), true));
        assertEquals(Set.of(a.id()), data.locked());
        assertFalse(AdminChanges.setLocked(book, data, a.id(), true), "Already locked");
        assertFalse(data.progressLocked(), "Locking one quest leaves the rest open");

        assertFalse(AdminChanges.setLocked(book, data, id("missing"), true));
        assertEquals(Set.of(a.id()), data.locked());

        assertTrue(AdminChanges.setLocked(book, data, a.id(), false));
        assertTrue(data.locked().isEmpty());
        assertFalse(AdminChanges.setLocked(book, data, a.id(), false), "Not locked");
    }

    // ------------------------------------------------------------------ setProgress

    @Test
    void setProgressClampsToTheObjectivesRange() {
        Quest a = quest("a").objective("o", 5, false).objective("other", 1, false).build();
        QuestBook book = book(a);

        QuestUpdate raised = update(book);
        assertTrue(AdminChanges.setProgress(raised, a.id(), "o", 99));
        assertEquals(5, data.get(a.id()).count("o"));
        assertFalse(data.get(a.id()).isCompleted(), "The other objective is not done");
        assertTrue(raised.changed.contains(a.id()));
        assertTrue(raised.reshapesFully(), "A count set directly can change what the player sees anywhere");
        assertTrue(raised.rebuildsActions());
        assertFalse(raised.resendsBook(), "No quest changed state");

        assertTrue(AdminChanges.setProgress(update(book), a.id(), "o", -3));
        assertEquals(0, data.get(a.id()).count("o"));
    }

    @Test
    void setProgressRefusesUnknownQuestsObjectivesAndUnchangedCounts() {
        Quest a = quest("a").objective("o", 5, false).build();
        QuestBook book = book(a);
        data.getOrCreate(a.id()).setCount("o", 2);

        QuestUpdate update = update(book);
        assertFalse(AdminChanges.setProgress(update, id("missing"), "o", 1));
        assertFalse(AdminChanges.setProgress(update, a.id(), "missing", 1));
        assertFalse(AdminChanges.setProgress(update, a.id(), "o", 2), "Already at 2");

        assertEquals(2, data.get(a.id()).count("o"));
        assertTrue(update.changed.isEmpty());
        assertFalse(update.reshapesFully());
        assertFalse(update.rebuildsActions());
    }

    @Test
    void setProgressThatFinishesTheObjectivesCompletesTheQuest() {
        Quest a = quest("a").objective("o", 2, false).build();
        Quest b = quest("b").requires("a").objective("o", 1, false).build();
        QuestBook book = book(a, b);
        QuestUpdate update = update(book);

        assertTrue(AdminChanges.setProgress(update, a.id(), "o", 2));

        assertTrue(data.get(a.id()).isCompleted());
        assertEquals(1, data.get(a.id()).completions());
        assertEquals(QuestState.ACTIVE, QuestStates.state(book, data, b));
        assertTrue(update.resendsBook());
        assertEquals(List.of(ClientboundNotifyPacket.Kind.COMPLETED), kinds(update, a));
        assertEquals(List.of(ClientboundNotifyPacket.Kind.UNLOCKED), kinds(update, b));
    }

    @Test
    void loweringACompletedQuestsCountUncompletesIt() {
        Quest a = quest("a").objective("o", 2, false).build();
        Quest b = quest("b").requires("a").objective("o", 1, false).build();
        QuestBook book = book(a, b);
        assertTrue(AdminChanges.setProgress(update(book), a.id(), "o", 2));
        data.getOrCreate(a.id()).setClaimed(true);

        QuestUpdate lowered = update(book);
        assertTrue(AdminChanges.setProgress(lowered, a.id(), "o", 1));

        QuestProgress progress = data.get(a.id());
        assertFalse(progress.isCompleted());
        assertFalse(progress.isClaimed(), "An uncompleted quest can be claimed again once it completes again");
        assertEquals(1, progress.count("o"));
        assertEquals(1, progress.completions(), "The completion still counts as done once");
        assertEquals(QuestState.ACTIVE, QuestStates.state(book, data, b), "So its dependent stays open");
        assertTrue(lowered.resendsBook());
        assertTrue(lowered.notifications.isEmpty(), "Uncompleting is not announced");
    }

    @Test
    void setProgressToTheSameCountUncompletesAQuestWhoseObjectivesAreNotDone() {
        Quest a = quest("a").objective("o", 3, false).build();
        QuestProgress progress = data.getOrCreate(a.id());
        progress.setCount("o", 1);
        progress.setCompletedAt(1L);

        QuestUpdate update = update(book(a));
        assertTrue(AdminChanges.setProgress(update, a.id(), "o", 1), "The count is unchanged, but the completion is wrong");

        assertFalse(data.get(a.id()).isCompleted());
        assertEquals(1, data.get(a.id()).count("o"));
        assertTrue(update.resendsBook());
    }

    @Test
    void aCancelledProgressEventChangesNothing() {
        Quest a = quest("a").objective("o", 3, false).build();
        List<Integer> asked = new ArrayList<>();
        QuestlinesEvents.QuestProgressing blocker = (player, quest, objective, previous, next) -> {
            asked.add(previous);
            asked.add(next);
            return EventResult.INTERRUPT_FALSE;
        };
        QuestlinesEvents.QUEST_PROGRESSING.register(blocker);
        try {
            QuestUpdate update = update(book(a));
            assertFalse(AdminChanges.setProgress(update, a.id(), "o", 7));
            assertEquals(List.of(0, 3), asked, "Listeners see the clamped count");
            assertEquals(0, data.get(a.id()).count("o"));
            assertTrue(update.changed.isEmpty());
            assertFalse(update.reshapesFully());
        } finally {
            QuestlinesEvents.QUEST_PROGRESSING.unregister(blocker);
        }
    }

    // ------------------------------------------------------------------ completeEach

    @Test
    void completeEachCompletesOnlyUnfinishedQuestsAndFillsTheirObjectives() {
        Quest done = quest("done").objective("o", 2, false).build();
        Quest open = quest("open").objective("o", 4, false).objective("p", 2, false).build();
        Quest locked = quest("locked").requires("never").objective("o", 1, false).build();
        QuestBook book = book(done, open, locked);
        data.getOrCreate(done.id()).setCompletedAt(1L);
        data.getOrCreate(done.id()).setCompletions(1);

        QuestUpdate update = update(book);
        assertEquals(2, AdminChanges.completeEach(update, book.quests()));

        assertEquals(1, data.get(done.id()).completions(), "An already completed quest is not completed again");
        assertTrue(data.get(open.id()).isCompleted());
        assertEquals(4, data.get(open.id()).count("o"));
        assertEquals(2, data.get(open.id()).count("p"));
        assertTrue(data.get(locked.id()).isCompleted(), "Locked quests are completed too");
        assertEquals(Set.of(open.id(), locked.id()), update.changed);
    }

    @Test
    void completeEachDoesNotCountCancelledCompletions() {
        Quest a = quest("a").objective("o", 1, false).build();
        Quest b = quest("b").objective("o", 1, false).build();
        QuestBook book = book(a, b);
        QuestlinesEvents.QuestCompleting blocker = (player, quest) -> quest.id().equals(b.id())
                ? EventResult.INTERRUPT_FALSE : EventResult.PASS;
        QuestlinesEvents.QUEST_COMPLETING.register(blocker);
        try {
            assertEquals(1, AdminChanges.completeEach(update(book), book.quests()));
            assertTrue(data.get(a.id()).isCompleted());
            assertFalse(data.get(b.id()).isCompleted());
            assertEquals(0, data.get(b.id()).count("o"));
        } finally {
            QuestlinesEvents.QUEST_COMPLETING.unregister(blocker);
        }
    }

    @Test
    void completeEachWithNothingLeftToCompleteLeavesTheUpdateEmpty() {
        Quest a = quest("a").objective("o", 1, false).build();
        data.getOrCreate(a.id()).setCompletedAt(1L);
        QuestBook book = book(a);

        QuestUpdate update = update(book);
        assertEquals(0, AdminChanges.completeEach(update, book.quests()));
        assertEquals(0, AdminChanges.completeEach(update, List.of()));
        assertFalse(update.resendsBook());
        assertTrue(update.changed.isEmpty());
    }
}
