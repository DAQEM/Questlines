package com.daqem.questlines.client.gui.book;

import com.daqem.questlines.book.QuestShape;
import com.daqem.questlines.book.Requirement;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.network.view.RequirementView;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.daqem.questlines.client.gui.book.BookFixtures.id;
import static com.daqem.questlines.client.gui.book.BookFixtures.quest;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

class QuestGraphTest {

    private static final Identifier LINE = id("line");

    private static RequirementView requires(Requirement.Kind kind, Identifier target) {
        return new RequirementView(kind, target, "", Requirement.State.COMPLETED, Component.literal(target.getPath()), false);
    }

    private static QuestView quest(String path, float x, float y, RequirementView... requires) {
        return BookFixtures.quest(path, LINE, x, y, QuestShape.SQUARE, List.of(requires), List.of(), List.of(), false, false);
    }

    @Test
    void emptyGraphHasZeroBounds() {
        QuestGraph graph = QuestGraph.of(List.of());
        assertEquals(0, graph.minX());
        assertEquals(0, graph.minY());
        assertEquals(0, graph.maxX());
        assertEquals(0, graph.maxY());
        assertNull(graph.quest(id("a")));
        assertNull(graph.questAt(0, 0));
        assertEquals(List.of(), graph.navigationNodes());
        assertEquals(Map.of(), graph.links());
        assertEquals(0, QuestGraph.EMPTY.maxX());
    }

    @Test
    void boundsAreInCanvasPixels() {
        QuestGraph graph = QuestGraph.of(List.of(quest("a", -1, 2), quest("b", 3, -0.5F), quest("c", 0.5F, 4)));
        assertEquals(-1 * QuestCanvas.GRID, graph.minX());
        assertEquals(-0.5F * QuestCanvas.GRID, graph.minY());
        assertEquals(3 * QuestCanvas.GRID, graph.maxX());
        assertEquals(4 * QuestCanvas.GRID, graph.maxY());
    }

    @Test
    void singleQuestBoundsCollapseToItsPosition() {
        QuestGraph graph = QuestGraph.of(List.of(quest("a", 2, 3)));
        assertEquals(64, graph.minX());
        assertEquals(64, graph.maxX());
        assertEquals(96, graph.minY());
        assertEquals(96, graph.maxY());
    }

    @Test
    void looksQuestsUpById() {
        QuestView a = quest("a", 0, 0);
        QuestGraph graph = QuestGraph.of(List.of(a, quest("b", 1, 0)));
        assertSame(a, graph.quest(id("a")));
        assertNull(graph.quest(id("missing")));
    }

    @Test
    void questAtHitsTheNodeAndPrefersTheTopmost() {
        QuestView under = quest("under", 0, 0);
        QuestView over = quest("over", 0.25F, 0);
        QuestView far = quest("far", 5, 5);
        QuestGraph graph = QuestGraph.of(List.of(under, over, far));
        // A 24 px node with one pixel of slack: 13 px from its centre still hits.
        assertSame(over, graph.questAt(4, 0), "the later quest is drawn on top");
        assertSame(under, graph.questAt(-13, 0));
        assertNull(graph.questAt(-14, 0));
        assertSame(far, graph.questAt(160, 160 + 13));
        assertNull(graph.questAt(80, 80));
    }

    @Test
    void diamondsKeepTheSameHitAreaAsTheirIcon() {
        QuestView diamond = BookFixtures.quest("diamond", LINE, 0, 0, QuestShape.DIAMOND, List.of(), List.of(), List.of(), false, false);
        QuestGraph graph = QuestGraph.of(List.of(diamond));
        assertSame(diamond, graph.questAt(13, 13));
        assertNull(graph.questAt(14, 0));
    }

    @Test
    void navigationNodesSitAtMapPositions() {
        QuestGraph graph = QuestGraph.of(List.of(quest("a", 1, 2), quest("b", -0.5F, 0)));
        assertEquals(List.of(new GraphNavigation.Node(id("a"), 32, 64), new GraphNavigation.Node(id("b"), -16, 0)),
                graph.navigationNodes());
    }

    @Test
    void linksJoinQuestsInBothDirectionsAndSkipQuestlinesAndOutsiders() {
        QuestGraph graph = QuestGraph.of(List.of(
                quest("a", 0, 0),
                quest("b", 1, 0, requires(Requirement.Kind.QUEST, id("a"))),
                quest("c", 2, 0, requires(Requirement.Kind.OBJECTIVE, id("b")), requires(Requirement.Kind.QUEST, id("a"))),
                quest("d", 3, 0, requires(Requirement.Kind.QUESTLINE, id("a")), requires(Requirement.Kind.QUEST, id("elsewhere")))));

        assertEquals(Map.of(
                id("a"), Set.of(id("b"), id("c")),
                id("b"), Set.of(id("a"), id("c")),
                id("c"), Set.of(id("a"), id("b"))), graph.links());
    }
}
