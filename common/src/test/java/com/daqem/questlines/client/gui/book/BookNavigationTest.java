package com.daqem.questlines.client.gui.book;

import com.daqem.questlines.book.QuestShape;
import com.daqem.questlines.network.view.CategoryView;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.network.view.QuestlineView;
import com.daqem.questlines.progress.QuestState;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class BookNavigationTest {

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("test", path);
    }

    private static QuestlineView line(String path, int order, @Nullable Identifier category) {
        return new QuestlineView(id(path), Component.literal(path), List.of(), Optional.empty(), order,
                Optional.ofNullable(category), Optional.empty());
    }

    private static QuestView quest(String path, Identifier lineId, float x, float y) {
        return QuestView.builder(id(path), lineId, Component.literal(path)).position(x, y).shape(QuestShape.SQUARE).build();
    }

    @Test
    void cyclesAcrossAllQuestlinesAndWrapsBackToFirst() {
        QuestlineView lineA = line("line_a", 0, null);
        QuestlineView lineB = line("line_b", 1, null);
        QuestView a1 = quest("line_a/a1", lineA.id(), 0, 0);
        QuestView b1 = quest("line_b/b1", lineB.id(), 0, 0);
        QuestView b2 = quest("line_b/b2", lineB.id(), 2, 0);

        Map<Identifier, List<QuestView>> byLine = Map.of(
                lineA.id(), List.of(a1),
                lineB.id(), List.of(b2, b1) // intentionally unsorted to test canvas ordering
        );
        Map<Identifier, QuestState> states = Map.of(
                a1.id(), QuestState.ACTIVE,
                b1.id(), QuestState.ACTIVE,
                b2.id(), QuestState.ACTIVE
        );

        List<QuestView> ring = BookNavigation.actionableRing(
                List.of(lineA, lineB), List.of(), l -> byLine.getOrDefault(l, List.of()), s -> states.getOrDefault(s, QuestState.LOCKED));
        assertEquals(List.of(a1.id(), b1.id(), b2.id()), ring.stream().map(QuestView::id).toList());

        // Start on lineA with nothing selected -> opens a1 (1/3).
        BookNavigation.NextTarget step1 = BookNavigation.findNext(ring, s -> states.getOrDefault(s, QuestState.LOCKED), lineA.id(), null);
        assertNotNull(step1);
        assertEquals(a1.id(), step1.quest().id());
        assertEquals(0, step1.index());

        // Next -> moves to lineB/b1 (2/3).
        BookNavigation.NextTarget step2 = BookNavigation.findNext(ring, s -> states.getOrDefault(s, QuestState.LOCKED), lineA.id(), a1.id());
        assertNotNull(step2);
        assertEquals(b1.id(), step2.quest().id());
        assertEquals(1, step2.index());

        // Next -> moves to lineB/b2 (3/3).
        BookNavigation.NextTarget step3 = BookNavigation.findNext(ring, s -> states.getOrDefault(s, QuestState.LOCKED), lineB.id(), b1.id());
        assertNotNull(step3);
        assertEquals(b2.id(), step3.quest().id());
        assertEquals(2, step3.index());

        // Next -> wraps cleanly back to lineA/a1 (1/3)!
        BookNavigation.NextTarget step4 = BookNavigation.findNext(ring, s -> states.getOrDefault(s, QuestState.LOCKED), lineB.id(), b2.id());
        assertNotNull(step4);
        assertEquals(a1.id(), step4.quest().id());
        assertEquals(0, step4.index());
    }

    @Test
    void respectsSidebarCategoryOrderAndWithinLinePriority() {
        CategoryView cat = new CategoryView(id("cat"), Component.literal("Cat"), 0, false);
        QuestlineView uncat = line("uncat", 10, null);
        QuestlineView inCat = line("in_cat", 0, cat.id());

        QuestView uActive = quest("uncat/active", uncat.id(), 0, 0);
        QuestView uClaim = quest("uncat/claim", uncat.id(), 5, 0);
        QuestView cAvail = quest("in_cat/avail", inCat.id(), 0, 0);
        QuestView cLocked = quest("in_cat/locked", inCat.id(), 1, 0);

        Map<Identifier, List<QuestView>> byLine = Map.of(
                uncat.id(), List.of(uActive, uClaim),
                inCat.id(), List.of(cAvail, cLocked)
        );
        Map<Identifier, QuestState> states = Map.of(
                uActive.id(), QuestState.ACTIVE,
                uClaim.id(), QuestState.COMPLETED,
                cAvail.id(), QuestState.AVAILABLE,
                cLocked.id(), QuestState.LOCKED
        );

        List<QuestView> ring = BookNavigation.actionableRing(
                List.of(inCat, uncat), List.of(cat), l -> byLine.getOrDefault(l, List.of()), s -> states.getOrDefault(s, QuestState.LOCKED));
        // Uncategorized appears first in the sidebar; within it COMPLETED precedes ACTIVE; LOCKED is excluded.
        assertEquals(List.of(uClaim.id(), uActive.id(), cAvail.id()), ring.stream().map(QuestView::id).toList());
    }

    @Test
    void returnsNullWhenOnlyActionableQuestIsAlreadySelected() {
        QuestlineView lineA = line("line_a", 0, null);
        QuestView only = quest("line_a/only", lineA.id(), 0, 0);
        Map<Identifier, QuestState> states = Map.of(only.id(), QuestState.ACTIVE);

        List<QuestView> ring = BookNavigation.actionableRing(
                List.of(lineA), List.of(), l -> List.of(only), s -> states.getOrDefault(s, QuestState.LOCKED));

        // When nothing is selected, picks `only`.
        BookNavigation.NextTarget first = BookNavigation.findNext(ring, s -> states.getOrDefault(s, QuestState.LOCKED), lineA.id(), null);
        assertNotNull(first);
        assertEquals(only.id(), first.quest().id());

        // Once `only` is selected, there is no other actionable quest to advance to.
        assertNull(BookNavigation.findNext(ring, s -> states.getOrDefault(s, QuestState.LOCKED), lineA.id(), only.id()));
    }

    @Test
    void prefersCurrentQuestlineWhenNothingSelectedThenFallsBackToHighestPriority() {
        QuestlineView lineA = line("line_a", 0, null);
        QuestlineView lineB = line("line_b", 1, null);
        QuestlineView lineC = line("line_c", 2, null);
        QuestView aActive = quest("line_a/a", lineA.id(), 0, 0);
        QuestView bClaim = quest("line_b/b", lineB.id(), 0, 0);

        Map<Identifier, List<QuestView>> byLine = Map.of(
                lineA.id(), List.of(aActive),
                lineB.id(), List.of(bClaim),
                lineC.id(), List.of()
        );
        Map<Identifier, QuestState> states = Map.of(
                aActive.id(), QuestState.ACTIVE,
                bClaim.id(), QuestState.COMPLETED
        );

        List<QuestView> ring = BookNavigation.actionableRing(
                List.of(lineA, lineB, lineC), List.of(), l -> byLine.getOrDefault(l, List.of()), s -> states.getOrDefault(s, QuestState.LOCKED));

        // Viewing lineA -> picks lineA's quest first.
        BookNavigation.NextTarget fromA = BookNavigation.findNext(ring, s -> states.getOrDefault(s, QuestState.LOCKED), lineA.id(), null);
        assertNotNull(fromA);
        assertEquals(aActive.id(), fromA.quest().id());

        // Viewing empty lineC -> falls back to highest priority overall (bClaim).
        BookNavigation.NextTarget fromC = BookNavigation.findNext(ring, s -> states.getOrDefault(s, QuestState.LOCKED), lineC.id(), null);
        assertNotNull(fromC);
        assertEquals(bClaim.id(), fromC.quest().id());
    }
}
