package com.daqem.questlines.client.gui.book;

import com.daqem.questlines.client.data.ClientQuestData;
import com.daqem.questlines.client.data.SeenTracker;
import com.daqem.questlines.network.view.QuestProgressView;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.network.view.QuestlineView;
import com.daqem.questlines.progress.QuestState;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static com.daqem.questlines.client.gui.book.BookFixtures.id;
import static com.daqem.questlines.client.gui.book.BookFixtures.quest;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BookSelectionTest {

    private final QuestlineView first = BookFixtures.line("first", 0);
    private final QuestlineView second = BookFixtures.line("second", 1);
    private final QuestView a1 = quest("a1", first.id(), 0, 0);
    private final QuestView a2 = quest("a2", first.id(), 4, 0);
    private final QuestView b1 = quest("b1", second.id(), 0, 0);

    private final QuestCanvas canvas = new QuestCanvas(null);
    private final BookFrame frame = new BookFrame();
    private int questlineChanges;
    private BookSelection selection;

    @BeforeEach
    void setUp() {
        BookSession.reset();
        canvas.setBounds(0, 0, 500, 300);
        frame.panelWidth = 184;
        selection = new BookSelection(canvas, frame, () -> questlineChanges++);
        load(List.of(first, second), List.of(a1, a2, b1), Map.of(a1.id(), QuestState.ACTIVE, a2.id(), QuestState.AVAILABLE,
                b1.id(), QuestState.COMPLETED));
    }

    @AfterEach
    void tearDown() {
        SeenTracker.reset();
        ClientQuestData.clear();
        BookSession.reset();
    }

    private static void load(List<QuestlineView> lines, List<QuestView> quests, Map<Identifier, QuestState> states) {
        BookFixtures.setBook(lines, quests, states.entrySet().stream()
                .map(entry -> new QuestProgressView(entry.getKey(), entry.getValue(), Map.of(), false)).toList());
    }

    @Test
    void validQuestlineFallsBackToTheFirstOne() {
        assertEquals(second.id(), BookSelection.validQuestline(second.id()));
        assertEquals(first.id(), BookSelection.validQuestline(id("removed")));
        assertEquals(first.id(), BookSelection.validQuestline(null));
        ClientQuestData.clear();
        assertNull(BookSelection.validQuestline(second.id()), "an empty book has no questline");
    }

    @Test
    void openingQuestlineIsHomeOnTheFirstVisitAndOtherwiseWhereItWasLeft() {
        assertNull(BookSelection.openingQuestline(null), "first visit of the session lands on the home page");
        assertEquals(second.id(), BookSelection.openingQuestline(b1.id()), "a quest to focus opens its questline");

        BookSession.questline = second.id();
        assertEquals(second.id(), BookSelection.openingQuestline(null));
        assertEquals(first.id(), BookSelection.openingQuestline(a1.id()));

        BookSession.questline = id("removed");
        assertEquals(first.id(), BookSelection.openingQuestline(null));

        BookSession.home = true;
        assertNull(BookSelection.openingQuestline(null), "the home page was shown last");
    }

    @Test
    void firstOpenLandsOnHomeWithTheFirstQuestlineLoaded() {
        selection.open(null);
        assertTrue(BookSession.home);
        assertEquals(first.id(), canvas.questline());
        assertEquals(first.id(), BookSession.questline);
        assertSame(first, selection.currentQuestline());
        assertNull(selection.selected());
    }

    @Test
    void openingWithAFocusSelectsTheQuestInItsQuestline() {
        selection.open(b1.id());
        assertFalse(BookSession.home);
        assertEquals(second.id(), canvas.questline());
        assertEquals(b1.id(), selection.selected());
        assertEquals(500 - 184, canvas.visibleX1, "the detail panel covers the right of the canvas");
        assertFalse(NewMarkers.isNew(b1.id()), "opening a quest clears its new dot");
        assertTrue(NewMarkers.isNew(a1.id()));
    }

    @Test
    void switchingQuestlinesDeselectsAndWidensTheCanvas() {
        selection.focus(a1.id(), true);
        int changes = questlineChanges;

        selection.selectQuestline(first.id());
        assertEquals(a1.id(), selection.selected(), "the open questline keeps its selection");
        assertEquals(changes, questlineChanges);

        selection.selectQuestline(second.id());
        assertNull(selection.selected());
        assertEquals(changes + 1, questlineChanges);
        assertEquals(500, canvas.visibleX1);
        assertEquals(second.id(), BookSession.questline);

        selection.selectQuestline(null);
        assertEquals(second.id(), canvas.questline(), "null keeps the open questline");
    }

    @Test
    void homeAndQuestlinePagesToggleTheHomeFlag() {
        selection.focus(a1.id(), true);
        selection.showHome();
        assertTrue(BookSession.home);
        assertNull(selection.selected());

        selection.openQuestline(second.id());
        assertFalse(BookSession.home);
        assertEquals(second.id(), canvas.questline());
    }

    @Test
    void openQuestStaysInTheOpenQuestlineOrFollowsTheQuest() {
        selection.focus(a1.id(), true);
        int changes = questlineChanges;
        selection.openQuest(a2.id());
        assertEquals(a2.id(), selection.selected());
        assertEquals(changes, questlineChanges);

        selection.openQuest(b1.id());
        assertEquals(b1.id(), selection.selected());
        assertEquals(second.id(), canvas.questline());

        selection.openQuest(id("missing"));
        assertEquals(b1.id(), selection.selected(), "unknown quests are ignored");
    }

    @Test
    void backAndForwardRevisitOpenedQuests() {
        assertFalse(selection.canGoBack());
        selection.focus(a1.id(), true);
        selection.openQuest(a2.id());
        selection.openQuest(b1.id());
        selection.focus(a1.id(), false);
        assertEquals(a1.id(), selection.selected());

        assertTrue(selection.canGoBack());
        selection.goBack();
        assertEquals(a2.id(), selection.selected(), "focusing without history did not add a1 again");
        assertEquals(first.id(), canvas.questline());
        selection.goBack();
        assertEquals(a1.id(), selection.selected());
        assertFalse(selection.canGoBack());

        selection.goForward();
        selection.goForward();
        assertEquals(b1.id(), selection.selected());
        assertEquals(second.id(), canvas.questline());
        assertFalse(selection.canGoForward());
        selection.goForward();
        assertEquals(b1.id(), selection.selected());
    }

    @Test
    void jumpToNextCyclesThroughActionableQuests() {
        selection.open(a1.id());
        BookNavigation.NextTarget next = selection.nextTarget();
        assertNotNull(next);
        selection.jumpToNext();
        assertEquals(next.quest().id(), selection.selected());
        assertTrue(List.of(a2.id(), b1.id()).contains(selection.selected()));
        assertEquals(ClientQuestData.quest(selection.selected()).questline(), canvas.questline(), "the canvas follows the quest");
    }

    @Test
    void newDataDropsASelectionThatIsGone() {
        selection.focus(a2.id(), true);
        load(List.of(first, second), List.of(a1, b1), Map.of());
        selection.onDataChanged();
        assertNull(selection.selected());
        assertEquals(first.id(), canvas.questline());
        assertEquals(1, canvas.quests().size(), "the canvas re-reads the questline");
    }

    @Test
    void newDataMovesOffARemovedQuestline() {
        selection.focus(b1.id(), true);
        load(List.of(first), List.of(a1, a2), Map.of());
        selection.onDataChanged();
        assertEquals(first.id(), canvas.questline());
        assertNull(selection.selected());

        selection.focus(a1.id(), true);
        selection.deselect();
        assertNull(selection.selected());
    }
}
