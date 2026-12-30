package com.daqem.questlines.engine;

import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.Requirement;
import com.daqem.questlines.book.Visibility;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.progress.PlayerQuestData;
import com.daqem.questlines.progress.QuestProgress;
import com.daqem.questlines.progress.QuestState;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static com.daqem.questlines.support.TestQuests.book;
import static com.daqem.questlines.support.TestQuests.id;
import static com.daqem.questlines.support.TestQuests.quest;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuestStatesTest {

    private final PlayerQuestData data = new PlayerQuestData();

    private void complete(String path) {
        data.getOrCreate(id(path)).setCompletedAt(1L);
    }

    @Test
    void lockedQuestsCannotProgress() {
        Quest a = quest("a").objective("o", 1, false).build();
        Quest b = quest("b").objective("o", 1, false).build();
        QuestBook book = book(a, b);
        assertTrue(QuestStates.canProgress(book, data, a));
        data.locked().add(a.id());
        assertFalse(QuestStates.canProgress(book, data, a));
        assertTrue(QuestStates.canProgress(book, data, b));
        // The lock freezes progress; the quest still shows as active.
        assertEquals(QuestState.ACTIVE, QuestStates.state(book, data, a));
        data.setProgressLocked(true);
        assertFalse(QuestStates.canProgress(book, data, b));
    }

    @Test
    void questWithoutRequirementsIsUnlocked() {
        Quest a = quest("a").objective("o", 1, false).build();
        QuestBook book = book(a);
        assertTrue(QuestStates.isUnlocked(book, data, a));
        assertEquals(QuestState.ACTIVE, QuestStates.state(book, data, a));
    }

    @Test
    void allModeNeedsEveryRequirement() {
        Quest a = quest("a").build();
        Quest b = quest("b").build();
        Quest c = quest("c").requires("a", "b").build();
        QuestBook book = book(a, b, c);
        assertEquals(QuestState.LOCKED, QuestStates.state(book, data, c));
        complete("a");
        assertFalse(QuestStates.isUnlocked(book, data, c));
        complete("b");
        assertTrue(QuestStates.isUnlocked(book, data, c));
        assertEquals(QuestState.ACTIVE, QuestStates.state(book, data, c));
    }

    @Test
    void anyModeNeedsOneRequirement() {
        Quest a = quest("a").build();
        Quest b = quest("b").build();
        Quest c = quest("c").requires("a", "b").any().build();
        QuestBook book = book(a, b, c);
        assertFalse(QuestStates.isUnlocked(book, data, c));
        complete("b");
        assertTrue(QuestStates.isUnlocked(book, data, c));
    }

    @Test
    void completedQuestWithRewardsWaitsForClaim() {
        Quest a = quest("a").objective("o", 1, false).reward().build();
        QuestBook book = book(a);
        complete("a");
        assertEquals(QuestState.COMPLETED, QuestStates.state(book, data, a));
        data.getOrCreate(id("a")).setClaimed(true);
        assertEquals(QuestState.CLAIMED, QuestStates.state(book, data, a));
    }

    @Test
    void completedQuestWithoutRewardsIsClaimed() {
        Quest a = quest("a").objective("o", 1, false).build();
        complete("a");
        assertEquals(QuestState.CLAIMED, QuestStates.state(book(a), data, a));
    }

    @Test
    void completedStaysCompletedEvenIfRequirementsAreReset() {
        Quest a = quest("a").build();
        Quest b = quest("b").requires("a").reward().build();
        complete("b");
        assertEquals(QuestState.COMPLETED, QuestStates.state(book(a, b), data, b));
    }

    @Test
    void objectivesDoneNeedsAllRequiredObjectives() {
        Quest quest = quest("a").objective("one", 3, false).objective("two", 1, false).objective("bonus", 2, true).build();
        QuestProgress progress = new QuestProgress();
        assertFalse(QuestStates.objectivesDone(quest, progress));
        progress.setCount("one", 3);
        assertFalse(QuestStates.objectivesDone(quest, progress));
        progress.setCount("two", 1);
        // The optional objective is not needed.
        assertTrue(QuestStates.objectivesDone(quest, progress));
    }

    @Test
    void objectivesDoneWithOnlyOptionalObjectivesNeedsOne() {
        Quest quest = quest("a").objective("x", 1, true).objective("y", 2, true).build();
        QuestProgress progress = new QuestProgress();
        assertFalse(QuestStates.objectivesDone(quest, progress));
        progress.setCount("y", 1);
        assertFalse(QuestStates.objectivesDone(quest, progress));
        progress.setCount("y", 2);
        assertTrue(QuestStates.objectivesDone(quest, progress));
    }

    @Test
    void objectivesDoneWithoutObjectives() {
        assertTrue(QuestStates.objectivesDone(quest("a").build(), new QuestProgress()));
    }

    @Test
    void objectiveCountIsAtLeastOne() {
        Quest quest = quest("a").objective("zero", 0, false).build();
        QuestProgress progress = new QuestProgress();
        assertFalse(QuestStates.objectivesDone(quest, progress));
        progress.setCount("zero", 1);
        assertTrue(QuestStates.objectivesDone(quest, progress));
    }

    @Test
    void simpleVisibilityModes() {
        Quest root = quest("root").build();
        Quest always = quest("always").requires("root").visibility(Visibility.ALWAYS).build();
        Quest unlocked = quest("unlocked").requires("root").visibility(Visibility.UNLOCKED).build();
        Quest completed = quest("completed").requires("root").visibility(Visibility.COMPLETED).build();
        QuestBook book = book(root, always, unlocked, completed);

        Map<Identifier, Boolean> visible = QuestStates.visibility(book, data);
        assertTrue(visible.get(id("always")));
        assertFalse(visible.get(id("unlocked")));
        assertFalse(visible.get(id("completed")));

        complete("root");
        visible = QuestStates.visibility(book, data);
        assertTrue(visible.get(id("unlocked")));
        assertFalse(visible.get(id("completed")));

        complete("completed");
        assertTrue(QuestStates.visibility(book, data).get(id("completed")));
    }

    @Test
    void requirementsVisibleFollowsChains() {
        // hidden (UNLOCKED, locked) <- a (REQUIREMENTS_VISIBLE) <- b (REQUIREMENTS_VISIBLE)
        Quest gate = quest("gate").build();
        Quest hidden = quest("hidden").requires("gate").visibility(Visibility.UNLOCKED).build();
        Quest a = quest("a").requires("hidden").visibility(Visibility.REQUIREMENTS_VISIBLE).build();
        Quest b = quest("b").requires("a").visibility(Visibility.REQUIREMENTS_VISIBLE).build();
        QuestBook book = book(b, a, hidden, gate);

        Map<Identifier, Boolean> visible = QuestStates.visibility(book, data);
        assertTrue(visible.get(id("gate")));
        assertFalse(visible.get(id("hidden")));
        assertFalse(visible.get(id("a")), "a's only requirement is invisible");
        assertFalse(visible.get(id("b")), "b's requirement chain is invisible");

        complete("gate");
        visible = QuestStates.visibility(book, data);
        assertTrue(visible.get(id("hidden")));
        assertTrue(visible.get(id("a")));
        assertTrue(visible.get(id("b")));
    }

    @Test
    void requirementsVisibleNeedsOnlyOneVisibleRequirement() {
        Quest shown = quest("shown").build();
        Quest secret = quest("secret").requires("shown").visibility(Visibility.COMPLETED).build();
        Quest child = quest("child").requires("secret", "shown").visibility(Visibility.REQUIREMENTS_VISIBLE).build();
        Map<Identifier, Boolean> visible = QuestStates.visibility(book(shown, secret, child), data);
        assertFalse(visible.get(id("secret")));
        assertTrue(visible.get(id("child")));
    }

    @Test
    void requirementsVisibleWithoutRequirementsIsVisible() {
        Quest a = quest("a").visibility(Visibility.REQUIREMENTS_VISIBLE).build();
        assertTrue(QuestStates.visibility(book(a), data).get(id("a")));
    }

    @Test
    void requirementsVisibleSurvivesCycles() {
        Quest a = quest("a").requires("b").visibility(Visibility.REQUIREMENTS_VISIBLE).build();
        Quest b = quest("b").requires("a").visibility(Visibility.REQUIREMENTS_VISIBLE).build();
        Map<Identifier, Boolean> visible = QuestStates.visibility(book(a, b), data);
        assertFalse(visible.get(id("a")));
        assertFalse(visible.get(id("b")));
    }

    @Test
    void atLeastModeNeedsNRequirements() {
        Quest a = quest("a").build();
        Quest b = quest("b").build();
        Quest c = quest("c").build();
        Quest d = quest("d").requires("a", "b", "c").atLeast(2).build();
        QuestBook book = book(a, b, c, d);

        assertFalse(QuestStates.isUnlocked(book, data, d));
        complete("a");
        assertFalse(QuestStates.isUnlocked(book, data, d));
        complete("c");
        assertTrue(QuestStates.isUnlocked(book, data, d));
    }

    @Test
    void startedRequirementUnlocksOnAnyProgress() {
        Quest a = quest("a").objective("logs", 3, false).build();
        Quest b = quest("b").requires(Requirement.quest(id("a"), Requirement.State.STARTED)).build();
        QuestBook book = book(a, b);

        assertFalse(QuestStates.isUnlocked(book, data, b));
        data.getOrCreate(id("a")).setCount("logs", 1);
        assertTrue(QuestStates.isUnlocked(book, data, b));
    }

    @Test
    void objectiveRequirementUnlocksWhenSingleObjectiveCompletes() {
        Quest a = quest("a").objective("first", 2, false).objective("second", 2, false).build();
        Quest onComplete = quest("b").requires(Requirement.objective(id("a"), "first", Requirement.State.COMPLETED)).build();
        Quest onStart = quest("c").requires(Requirement.objective(id("a"), "first", Requirement.State.STARTED)).build();
        QuestBook book = book(a, onComplete, onStart);

        assertFalse(QuestStates.isUnlocked(book, data, onStart));
        assertFalse(QuestStates.isUnlocked(book, data, onComplete));
        data.getOrCreate(id("a")).setCount("first", 1);
        assertTrue(QuestStates.isUnlocked(book, data, onStart));
        assertFalse(QuestStates.isUnlocked(book, data, onComplete));
        data.getOrCreate(id("a")).setCount("first", 2);
        assertTrue(QuestStates.isUnlocked(book, data, onComplete));
    }

    @Test
    void questlineRequirementIgnoresOptionalQuestsAndSupportsStarted() {
        Quest a = quest("intro/a").questline("intro").objective("o", 2, false).build();
        Quest b = quest("intro/b").questline("intro").build();
        Quest opt = quest("intro/opt").questline("intro").optional().build();
        Quest needAll = quest("next/done").questline("next").requires(Requirement.questline(id("intro"), Requirement.State.COMPLETED)).build();
        Quest needStart = quest("next/start").questline("next").requires(Requirement.questline(id("intro"), Requirement.State.STARTED)).build();
        QuestBook book = book(a, b, opt, needAll, needStart);

        assertFalse(QuestStates.isUnlocked(book, data, needStart));
        assertFalse(QuestStates.isUnlocked(book, data, needAll));

        data.getOrCreate(id("intro/a")).setCount("o", 1);
        assertTrue(QuestStates.isUnlocked(book, data, needStart));
        assertFalse(QuestStates.isUnlocked(book, data, needAll));

        complete("intro/a");
        assertFalse(QuestStates.isUnlocked(book, data, needAll));
        complete("intro/b");
        // opt is optional, so the questline is complete without it.
        assertTrue(QuestStates.isUnlocked(book, data, needAll));
    }

    @Test
    void exclusiveGroupExcludesSiblingsAndAllowsQuestlineCompletion() {
        Quest a = quest("branch/a").questline("branch").exclusiveGroup("pick").build();
        Quest b = quest("branch/b").questline("branch").exclusiveGroup("pick").build();
        Quest after = quest("next/after").questline("next").requires(Requirement.questline(id("branch"), Requirement.State.COMPLETED)).build();
        QuestBook book = book(a, b, after);

        assertEquals(QuestState.ACTIVE, QuestStates.state(book, data, a));
        assertEquals(QuestState.ACTIVE, QuestStates.state(book, data, b));
        assertFalse(QuestStates.isUnlocked(book, data, after));

        complete("branch/a");
        assertEquals(QuestState.CLAIMED, QuestStates.state(book, data, a));
        assertEquals(QuestState.EXCLUDED, QuestStates.state(book, data, b));
        assertTrue(QuestStates.isUnlocked(book, data, after), "Excluded sibling must not block questline completion");
    }

    @Test
    void sequentialObjectivesUnlockAndRevealInOrder() {
        Quest q = quest("seq").sequential()
                .objective("first", 2, false, false)
                .objective("bonus", 1, true, true)
                .objective("second", 1, false, true)
                .build();
        QuestProgress progress = new QuestProgress();

        assertTrue(QuestStates.isObjectiveUnlocked(q, progress, 0));
        assertFalse(QuestStates.isObjectiveUnlocked(q, progress, 1));
        assertFalse(QuestStates.isObjectiveUnlocked(q, progress, 2));
        assertTrue(QuestStates.isObjectiveVisible(q, progress, 0));
        assertFalse(QuestStates.isObjectiveVisible(q, progress, 1));
        assertFalse(QuestStates.isObjectiveVisible(q, progress, 2));

        progress.setCount("first", 2);
        // Optional objective does not block the required objective after it.
        assertTrue(QuestStates.isObjectiveUnlocked(q, progress, 1));
        assertTrue(QuestStates.isObjectiveUnlocked(q, progress, 2));
        assertTrue(QuestStates.isObjectiveVisible(q, progress, 1));
        assertTrue(QuestStates.isObjectiveVisible(q, progress, 2));
    }

    @Test
    void visibilityNeverStaysHiddenEvenWhenActiveOrCompleted() {
        Quest hidden = quest("hidden").visibility(Visibility.NEVER).build();
        QuestBook book = book(hidden);
        assertFalse(QuestStates.visibility(book, data).get(id("hidden")));
        complete("hidden");
        assertFalse(QuestStates.visibility(book, data).get(id("hidden")));
    }

    @Test
    void manualAcceptEntersAvailableAndExcludesSiblingsOnAccept() {
        Quest a = quest("a").manualAccept().exclusiveGroup("guild").objective("o", 1, false).build();
        Quest b = quest("b").manualAccept().exclusiveGroup("guild").objective("o", 1, false).build();
        QuestBook book = book(a, b);

        assertEquals(QuestState.AVAILABLE, QuestStates.state(book, data, a));
        assertEquals(QuestState.AVAILABLE, QuestStates.state(book, data, b));
        assertFalse(QuestStates.canProgress(book, data, a));

        data.getOrCreate(id("a")).setAccepted(true);
        assertEquals(QuestState.ACTIVE, QuestStates.state(book, data, a));
        assertEquals(QuestState.EXCLUDED, QuestStates.state(book, data, b));
        assertTrue(QuestStates.isStarted(data, id("a")));
    }

    @Test
    void progressBeforeUnlockAllowsTrackingWhileLockedAndAliasesMigrateProgress() {
        Quest gate = quest("gate").build();
        Quest early = quest("early").requires("gate").progressBeforeUnlock().alias("legacy_early").objective("o", 2, false).build();
        QuestBook book = book(gate, early);

        assertEquals(QuestState.LOCKED, QuestStates.state(book, data, early));
        assertTrue(QuestStates.canProgress(book, data, early));

        data.getOrCreate(id("legacy_early")).setCount("o", 2);
        data.migrateAliases(book);
        assertEquals(2, data.get(id("early")).count("o"));
    }

    @Test
    void revealAfterObjectivesHidesLaterObjectivesUntilEnoughAreDone() {
        Quest a = quest("a").objective("one", 1, false).objective("two", 2, false).objective("three", 1, false)
                .revealAfter(1).build();
        QuestProgress progress = data.getOrCreate(a.id());
        assertFalse(QuestStates.isRevealed(a, progress));
        assertFalse(QuestStates.isObjectivePlaceholder(a, progress, 0));
        assertTrue(QuestStates.isObjectivePlaceholder(a, progress, 1));
        assertTrue(QuestStates.isObjectivePlaceholder(a, progress, 2));
        // Partial progress is not "done".
        progress.setCount("two", 1);
        assertFalse(QuestStates.isRevealed(a, progress));
        // Any objective counts, not only the shown ones.
        progress.setCount("two", 2);
        assertTrue(QuestStates.isRevealed(a, progress));
        assertFalse(QuestStates.isObjectivePlaceholder(a, progress, 2));
    }

    @Test
    void revealAfterObjectivesIsOffWhenZeroTooLargeOrCompleted() {
        Quest none = quest("none").objective("one", 1, false).objective("two", 1, false).build();
        Quest all = quest("all").objective("one", 1, false).objective("two", 1, false).revealAfter(2).build();
        Quest done = quest("done").objective("one", 1, false).objective("two", 1, false).revealAfter(1).build();
        assertTrue(QuestStates.isRevealed(none, data.get(none.id())));
        assertTrue(QuestStates.isRevealed(all, data.get(all.id())));
        complete("done");
        assertTrue(QuestStates.isRevealed(done, data.get(done.id())));
    }

    @Test
    void placeholderQuestsAreSentUnderAHiddenIdWithoutDetails() {
        Quest a = quest("a").objective("one", 1, false).build();
        Quest b = quest("secret_vault").requires("a").visibility(Visibility.UNLOCKED).placeholder().objective("secret", 1, false).build();
        Quest c = quest("c").requires("a").visibility(Visibility.UNLOCKED).objective("x", 1, false).build();
        QuestBook book = book(a, b, c);
        BookViews.Shape shape = BookViews.shape(book, data);
        assertTrue(shape.placeholders().contains(b.id()));
        assertFalse(shape.placeholders().contains(c.id()));
        var view = BookViews.build(book, data, shape);
        Identifier hidden = BookViews.placeholderId(b.id());
        assertTrue(QuestView.isPlaceholderId(hidden));
        assertFalse(hidden.toString().contains("secret") || hidden.toString().contains("test:"), "the hidden id must not contain the quest id");
        var placeholder = view.quests().stream().filter(v -> v.id().equals(hidden)).findFirst().orElseThrow();
        assertEquals("???", placeholder.title().getString());
        assertTrue(placeholder.detailsHidden());
        assertTrue(placeholder.objectives().isEmpty());
        assertTrue(view.quests().stream().noneMatch(v -> v.id().equals(b.id()) || v.id().equals(c.id())));
        complete("a");
        BookViews.Shape unlocked = BookViews.shape(book, data);
        assertTrue(unlocked.visible().contains(b.id()));
        assertFalse(unlocked.placeholders().contains(b.id()));
    }
}
