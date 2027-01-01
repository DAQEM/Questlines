package com.daqem.questlines.client.gui.book;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChipLayoutTest {

    private static final int[] NORMAL = {58, 70, 62, 72};

    @Test
    void labelledChipsStayOnOneRowWhenTheyFit() {
        ChipLayout layout = ChipLayout.place(NORMAL, 13, 3, 300, false, 2);
        assertFalse(layout.compact());
        assertEquals(1, layout.rows());
        // The same places as chips laid out one after the other, 3 apart.
        assertEquals(new FlowLayout.Slot(0, 0, 58), layout.slots()[0]);
        assertEquals(new FlowLayout.Slot(61, 0, 70), layout.slots()[1]);
        assertEquals(new FlowLayout.Slot(134, 0, 62), layout.slots()[2]);
        assertEquals(new FlowLayout.Slot(199, 0, 72), layout.slots()[3]);
    }

    @Test
    void normalTextShrinksToDotsInsteadOfWrapping() {
        ChipLayout layout = ChipLayout.place(NORMAL, 13, 3, 200, false, 2);
        assertTrue(layout.compact());
        assertEquals(1, layout.rows());
        assertEquals(new FlowLayout.Slot(16, 0, 13), layout.slots()[1]);
    }

    @Test
    void enlargedTextWrapsIntoRowsBeforeShrinkingToDots() {
        int[] big = {110, 134, 118, 138};
        ChipLayout wrapped = ChipLayout.place(big, 22, 3, 290, true, 2);
        assertFalse(wrapped.compact());
        assertEquals(2, wrapped.rows());
        for (FlowLayout.Slot slot : wrapped.slots()) {
            assertTrue(slot.x() + slot.width() <= 290);
        }
        for (int i = 0; i < big.length; i++) {
            assertEquals(big[i], wrapped.slots()[i].width(), "labels are never cut");
        }
        // Three rows would cover too much of the canvas: dots instead.
        ChipLayout dots = ChipLayout.place(big, 22, 3, 150, true, 2);
        assertTrue(dots.compact());
        assertEquals(1, dots.rows());
    }

    @Test
    void aChipWiderThanTheCanvasFallsBackToDots() {
        ChipLayout layout = ChipLayout.place(new int[]{40, 260}, 22, 3, 200, true, 4);
        assertTrue(layout.compact());
    }
}
