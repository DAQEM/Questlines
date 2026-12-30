package com.daqem.questlines.client.gui.book;

import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.daqem.questlines.client.gui.book.GraphNavigation.Direction.DOWN;
import static com.daqem.questlines.client.gui.book.GraphNavigation.Direction.LEFT;
import static com.daqem.questlines.client.gui.book.GraphNavigation.Direction.RIGHT;
import static com.daqem.questlines.client.gui.book.GraphNavigation.Direction.UP;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class GraphNavigationTest {

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("test", path);
    }

    private static GraphNavigation.Node node(String path, double x, double y) {
        return new GraphNavigation.Node(id(path), x, y);
    }

    //   a(0,0) ── b(2,0) ── c(4,0)
    //               │
    //             d(2.5,2)        e(1,3) (not linked)
    private static final List<GraphNavigation.Node> NODES = List.of(
            node("a", 0, 0), node("b", 2, 0), node("c", 4, 0), node("d", 2.5, 2), node("e", 1, 3));
    private static final Map<Identifier, Set<Identifier>> LINKS = Map.of(
            id("a"), Set.of(id("b")),
            id("b"), Set.of(id("a"), id("c"), id("d")),
            id("c"), Set.of(id("b")),
            id("d"), Set.of(id("b")));

    @Test
    void followsLinesFirst() {
        assertEquals(id("b"), GraphNavigation.step(NODES, LINKS, id("a"), RIGHT));
        assertEquals(id("c"), GraphNavigation.step(NODES, LINKS, id("b"), RIGHT));
        assertEquals(id("a"), GraphNavigation.step(NODES, LINKS, id("b"), LEFT));
        // d is linked and below b, slightly to the right.
        assertEquals(id("d"), GraphNavigation.step(NODES, LINKS, id("b"), DOWN));
        assertEquals(id("b"), GraphNavigation.step(NODES, LINKS, id("d"), UP));
    }

    @Test
    void jumpsToTheNearestQuestWithoutALine() {
        // e is not linked to d; it is the only quest to the left of d at all.
        assertEquals(id("e"), GraphNavigation.step(NODES, LINKS, id("d"), LEFT));
        // Nothing is below e.
        assertNull(GraphNavigation.step(NODES, LINKS, id("e"), DOWN));
        // From a, down: e is closer to straight down than d.
        assertEquals(id("e"), GraphNavigation.step(NODES, LINKS, id("a"), DOWN));
    }

    @Test
    void unknownStartHasNoStep() {
        assertNull(GraphNavigation.step(NODES, LINKS, id("missing"), RIGHT));
    }

    @Test
    void nearestPicksTheClosestQuest() {
        assertEquals(id("b"), GraphNavigation.nearest(NODES, 2.2, 0.4));
        assertEquals(id("e"), GraphNavigation.nearest(NODES, 0, 5));
        assertNull(GraphNavigation.nearest(List.of(), 0, 0));
    }

    @Test
    void cycleWrapsAround() {
        List<Identifier> order = List.of(id("a"), id("b"), id("c"));
        assertEquals(id("a"), GraphNavigation.cycle(order, null, true));
        assertEquals(id("c"), GraphNavigation.cycle(order, null, false));
        assertEquals(id("b"), GraphNavigation.cycle(order, id("a"), true));
        assertEquals(id("a"), GraphNavigation.cycle(order, id("c"), true));
        assertEquals(id("c"), GraphNavigation.cycle(order, id("a"), false));
        assertNull(GraphNavigation.cycle(List.of(), id("a"), true));
    }
}
