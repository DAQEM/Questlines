package com.daqem.questlines.client.gui.packmaker;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The canvas of a 480x270 GUI: x 133..467, y 31..257; the toolbar's single row at 1x spans y 238..252. */
class PlaytestLayoutTest {

    private static final int X = 138;
    private static final int TOP = 20 + 31;

    private static void assertClear(PlaytestLayout layout, int right, List<int[]> obstacles) {
        List<int[]> rects = layout.rectangles(20);
        for (int i = 0; i < rects.size(); i++) {
            int[] a = rects.get(i);
            assertTrue(a[2] <= right, "control " + i + " reaches under the panel");
            for (int[] o : obstacles) {
                assertFalse(PlaytestLayout.intersects(a, o), "control " + i + " overlaps an obstacle");
            }
            for (int j = i + 1; j < rects.size(); j++) {
                assertFalse(PlaytestLayout.intersects(a, rects.get(j)), i + " overlaps " + j);
            }
        }
    }

    @Test
    void barSitsAboveTheToolbarAtNormalSize() {
        int toolbarTop = 238;
        int[] toolbar = {138, 238, 330, 252};
        List<int[]> obstacles = List.of(new int[]{432, 238, 462, 252});
        PlaytestLayout layout = PlaytestLayout.place(X, TOP, toolbarTop - 3, 462, new int[]{75, 53}, 14, 0, 0, 100, obstacles);
        assertArrayEquals(new int[]{138, 221, 75}, layout.buttons()[0]);
        assertArrayEquals(new int[]{216, 221, 53}, layout.buttons()[1]);
        assertEquals(221, layout.barTop());
        assertEquals(273, layout.banner()[0]);
        assertNull(layout.box());
        assertClear(layout, 462, List.of(toolbar, obstacles.getFirst()));
    }

    @Test
    void barKeepsLeftOfTheMinimapItReaches() {
        int[] minimap = {300, 160, 462, 233};
        PlaytestLayout layout = PlaytestLayout.place(X, TOP, 235, 462, new int[]{75, 53}, 14, 0, 0, 100, List.of(minimap));
        assertEquals(minimap[0] - PlaytestLayout.MARGIN - layout.banner()[0], layout.banner()[2]);
        assertClear(layout, 462, List.of(minimap));
    }

    @Test
    void largeTextWrapsTheBarAndStaysClearOfTheMinimapAndEditButton() {
        // 2x: buttons 24 high and twice as wide; the toolbar took two rows (top at 202); the minimap reaches y 140.
        int[] minimap = {350, 140, 462, 233};
        int[] edit = {410, 228, 462, 252};
        PlaytestLayout layout = PlaytestLayout.place(X, TOP, 199, 462, new int[]{140, 96}, 24, 0, 0, 100, List.of(minimap, edit));
        assertEquals(2, layout.buttons()[1][1] == layout.buttons()[0][1] ? 1 : 2, "the bar wraps when the minimap leaves too little room");
        assertClear(layout, 462, List.of(minimap, edit));
        assertTrue(layout.barTop() >= TOP);
    }

    @Test
    void withoutAToolbarTheBarStopsBeforeTheEditButton() {
        int[] edit = {432, 238, 462, 252};
        PlaytestLayout layout = PlaytestLayout.place(X, TOP, 252, 462, new int[]{75, 53}, 14, 0, 0, 100, List.of(edit));
        assertEquals(238, layout.barTop());
        assertEquals(edit[0] - PlaytestLayout.MARGIN, layout.banner()[0] + layout.banner()[2]);
        assertClear(layout, 462, List.of(edit));
    }

    @Test
    void questBoxSitsAboveTheBarLeftOfThePanel() {
        // Detail panel open: the visible canvas ends at 283.
        PlaytestLayout layout = PlaytestLayout.place(X, TOP, 235, 278, new int[]{75, 53}, 14, 142, 55, 100, List.of());
        int[] box = layout.box();
        assertNotNull(box);
        assertArrayEquals(new int[]{138, 162, 278, 217}, box);
        assertClear(layout, 278, List.of());
    }

    @Test
    void questBoxIsLeftOutWhenItWouldReachTheChips() {
        PlaytestLayout layout = PlaytestLayout.place(X, 150, 235, 278, new int[]{75, 53}, 14, 142, 80, 100, List.of());
        assertNull(layout.box());
    }
}
