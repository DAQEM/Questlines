package com.daqem.questlines.engine;

import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.Requirement;
import com.daqem.questlines.book.Visibility;
import com.daqem.questlines.progress.PlayerQuestData;
import com.daqem.questlines.support.TestQuests;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import static com.daqem.questlines.support.TestQuests.id;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link BookViews#reshape}, the incremental shape the engine uses after updates that only change objective counts,
 * must always agree with a full {@link BookViews#shape}.
 */
class BookShapeTest {

    private static final QuestBook BOOK = TestQuests.book(
            TestQuests.quest("start").objective("a", 3, false).objective("b", 2, false, true).build(),
            TestQuests.quest("sequence").sequential().objective("one", 2, false).objective("two", 2, false, true)
                    .objective("three", 1, false, true).build(),
            TestQuests.quest("reveal").revealAfter(1).objective("x", 2, false).objective("y", 2, false)
                    .objective("z", 2, false).build(),
            TestQuests.quest("next").requires("start").visibility(Visibility.UNLOCKED).objective("c", 5, false).build(),
            TestQuests.quest("secret").requires("next").visibility(Visibility.REQUIREMENTS_VISIBLE).placeholder()
                    .objective("d", 1, false).build(),
            // Stays locked behind "next", while its other requirements turn met by counts alone.
            TestQuests.quest("watcher").questline("watching")
                    .requires(Requirement.objective(id("start"), "a", Requirement.State.STARTED),
                            Requirement.objective(id("start"), "a", Requirement.State.COMPLETED),
                            Requirement.quest(id("sequence"), Requirement.State.STARTED),
                            Requirement.questline(TestQuests.LINE, Requirement.State.STARTED),
                            Requirement.quest(id("next")))
                    .objective("e", 1, false).build());

    @Test
    void unchangedCountsKeepTheSameShape() {
        PlayerQuestData data = new PlayerQuestData();
        BookViews.Shape shape = BookViews.shape(BOOK, data);
        assertSame(shape, BookViews.reshape(shape, BOOK, data, Set.of(id("start"))));
    }

    @Test
    void revealedObjectivesChangeTheShape() {
        PlayerQuestData data = new PlayerQuestData();
        BookViews.Shape before = BookViews.shape(BOOK, data);
        // "b" is hidden until "a" is done; "y" and "z" are placeholders until one objective is done.
        data.getOrCreate(id("start")).setCount("a", 3);
        data.getOrCreate(id("reveal")).setCount("x", 2);
        BookViews.Shape after = BookViews.reshape(before, BOOK, data, List.of(id("start"), id("reveal")));
        assertNotSame(before, after);
        assertEquals(BookViews.shape(BOOK, data), after);
    }

    @Test
    void requirementsTurnedMetByCountsChangeTheShape() {
        PlayerQuestData data = new PlayerQuestData();
        BookViews.Shape before = BookViews.shape(BOOK, data);
        Requirement started = Requirement.objective(id("start"), "a", Requirement.State.STARTED);
        assertFalse(before.metRequirements().contains(started));
        data.getOrCreate(id("start")).setCount("a", 1);
        BookViews.Shape after = BookViews.reshape(before, BOOK, data, Set.of(id("start")));
        assertNotSame(before, after);
        assertTrue(after.metRequirements().contains(started));
        assertTrue(after.metRequirements().contains(Requirement.questline(TestQuests.LINE, Requirement.State.STARTED)));
        assertEquals(BookViews.shape(BOOK, data), after);
    }

    @Test
    void inboxSizeIsTracked() {
        PlayerQuestData data = new PlayerQuestData();
        BookViews.Shape before = BookViews.shape(BOOK, data);
        data.inbox().add(new ItemStackTemplate(Items.STONE));
        assertEquals(BookViews.shape(BOOK, data), BookViews.reshape(before, BOOK, data, Set.of()));
    }

    /**
     * The engine only rebuilds the whole shape for updates that mark a structural change (or a full shape). These are
     * the changes it makes without either: none of them may change the shape, or the book would go stale.
     */
    @Test
    void changesTheEngineMakesWithoutAStructuralFlagKeepTheShape() {
        QuestBook book = TestQuests.book(
                TestQuests.quest("done").reward().objective("a", 1, false).build(),
                TestQuests.quest("after").requires("done").visibility(Visibility.UNLOCKED).reward()
                        .objective("b", 2, false).build(),
                TestQuests.quest("shown").requires("after").visibility(Visibility.COMPLETED).objective("c", 1, false).build(),
                TestQuests.quest("hint").requires("after").visibility(Visibility.REQUIREMENTS_VISIBLE)
                        .objective("d", 1, false).build());
        PlayerQuestData data = new PlayerQuestData();
        var done = data.getOrCreate(id("done"));
        done.setCount("a", 1);
        done.setCompletedAt(1L);
        done.setCompletions(1);
        BookViews.Shape before = BookViews.shape(book, data);

        // Claiming, and an admin resetting the claim (claim, claim all, unfreezing, reset_rewards).
        done.setClaimed(true);
        assertEquals(before, BookViews.shape(book, data));
        done.setClaimed(false);
        // Admin locks and reward freezes only stop progress and claims; they go out with a full refresh anyway.
        data.locked().add(id("after"));
        data.setProgressLocked(true);
        data.setRewardsFrozen(true);
        assertEquals(before, BookViews.shape(book, data));
        // Pinning, a timed quest's clock starting, team contributions and a once reward being given.
        data.pinned().add(id("after"));
        var after = data.getOrCreate(id("after"));
        after.setStartedAt(5L);
        after.addContribution(UUID.randomUUID(), 1);
        after.grantedOnce().add(0);
        assertEquals(before, BookViews.shape(book, data));
        // Progress that completes nothing (an event, a hand-in at the Submission Station, a detector block).
        after.setCount("b", 1);
        assertEquals(BookViews.shape(book, data), BookViews.reshape(before, book, data, Set.of(id("after"))));
    }

    /** Random count changes that complete no quest: the incremental shape always equals the full one. */
    @Test
    void randomCountChangesAgreeWithAFullRebuild() {
        Random random = new Random(42);
        for (int round = 0; round < 200; round++) {
            PlayerQuestData data = new PlayerQuestData();
            BookViews.Shape shape = BookViews.shape(BOOK, data);
            for (int step = 0; step < 6; step++) {
                List<Quest> quests = List.copyOf(BOOK.quests());
                Quest quest = quests.get(random.nextInt(quests.size()));
                var objective = quest.objectives().get(random.nextInt(quest.objectives().size()));
                int count = random.nextInt(objective.count() + 1);
                var progress = data.getOrCreate(quest.id());
                int previous = progress.count(objective.id());
                progress.setCount(objective.id(), count);
                if (QuestStates.objectivesDone(quest, progress)) {
                    // Completing a quest is a structural change, which always rebuilds the full shape.
                    progress.setCount(objective.id(), previous);
                    continue;
                }
                shape = BookViews.reshape(shape, BOOK, data, Set.of(quest.id()));
                assertEquals(BookViews.shape(BOOK, data), shape, "round " + round + ", step " + step);
            }
        }
    }
}
