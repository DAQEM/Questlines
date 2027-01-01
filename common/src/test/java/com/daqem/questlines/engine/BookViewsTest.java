package com.daqem.questlines.engine;

import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.Requirement;
import com.daqem.questlines.network.view.BookView;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.network.view.QuestlineView;
import com.daqem.questlines.network.view.RequirementView;
import com.daqem.questlines.progress.PlayerQuestData;
import com.daqem.questlines.progress.QuestProgress;
import com.daqem.questlines.support.TestQuests;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.daqem.questlines.support.TestQuests.id;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The client shows whether requirements are met and questlines complete exactly as the server decides them, so the
 * book view carries {@link QuestStates}' answers instead of letting the client work them out again.
 */
class BookViewsTest {

    private static void complete(PlayerQuestData data, String quest) {
        QuestProgress progress = data.getOrCreate(id(quest));
        progress.setCompletedAt(1L);
        progress.setCompletions(1);
    }

    private static BookView view(QuestBook book, PlayerQuestData data) {
        return BookViews.build(book, data, BookViews.shape(book, data));
    }

    private static QuestlineView questline(BookView view, Identifier id) {
        return view.questlines().stream().filter(line -> line.id().equals(id)).findFirst().orElseThrow();
    }

    private static QuestView quest(BookView view, String path) {
        return view.quests().stream().filter(quest -> quest.id().equals(id(path))).findFirst().orElseThrow();
    }

    @Test
    void questlineCompletionSkipsExcludedQuestsAndAcceptsAnOptionalOnlyLine() {
        QuestBook book = TestQuests.book(
                TestQuests.quest("pick_a").questline("main").exclusiveGroup("pick").objective("a", 1, false).build(),
                TestQuests.quest("pick_b").questline("main").exclusiveGroup("pick").objective("b", 1, false).build(),
                TestQuests.quest("finale").questline("main").objective("c", 1, false).build(),
                TestQuests.quest("extra").questline("side").optional().objective("d", 1, false).build(),
                TestQuests.quest("bonus").questline("side").optional().objective("e", 1, false).build());
        PlayerQuestData data = new PlayerQuestData();
        BookView before = view(book, data);
        assertFalse(questline(before, id("main")).completed());
        assertFalse(questline(before, id("side")).completed());

        // "pick_b" is shut out by the exclusive group, and one optional quest completes an all-optional line.
        complete(data, "pick_a");
        complete(data, "finale");
        complete(data, "extra");
        BookView after = view(book, data);
        assertTrue(questline(after, id("main")).completed());
        assertTrue(questline(after, id("side")).completed());
    }

    @Test
    void requirementFlagsFollowTheServerRules() {
        QuestBook book = TestQuests.book(
                TestQuests.quest("repeat").objective("a", 1, false).build(),
                TestQuests.quest("accepted").manualAccept().objective("b", 1, false).build(),
                TestQuests.quest("done").objective("c", 1, false).build(),
                TestQuests.quest("gate").requires(
                        Requirement.quest(id("repeat")),
                        Requirement.quest(id("accepted"), Requirement.State.STARTED),
                        Requirement.objective(id("done"), "missing", Requirement.State.STARTED),
                        Requirement.objective(id("done"), "c", Requirement.State.COMPLETED)).objective("d", 1, false).build());
        PlayerQuestData data = new PlayerQuestData();
        // A repeating quest that started over still counts as completed.
        QuestProgress repeat = data.getOrCreate(id("repeat"));
        repeat.setCompletions(1);
        // A manually accepted quest counts as started before any progress.
        data.getOrCreate(id("accepted")).setAccepted(true);
        complete(data, "done");

        List<Boolean> met = quest(view(book, data), "gate").requires().stream().map(RequirementView::met).toList();
        // An objective the quest does not have is never met.
        assertEquals(List.of(true, true, false, true), met);
    }
}
