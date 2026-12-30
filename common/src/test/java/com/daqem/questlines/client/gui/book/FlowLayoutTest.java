package com.daqem.questlines.client.gui.book;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FlowLayoutTest {

    @Test
    void keepsOneRowWhenEverythingFits() {
        FlowLayout.Slot[] slots = FlowLayout.flow(new int[]{20, 30, 40}, 3, 96);
        assertEquals(1, FlowLayout.rows(slots));
        assertEquals(0, slots[0].x());
        assertEquals(23, slots[1].x());
        assertEquals(56, slots[2].x());
    }

    @Test
    void wrapsWithoutOverlapAndShrinksItemsWiderThanTheRow() {
        int[] widths = {50, 60, 70, 200, 10};
        FlowLayout.Slot[] slots = FlowLayout.flow(widths, 3, 120);
        assertEquals(4, FlowLayout.rows(slots));
        assertEquals(new FlowLayout.Slot(0, 0, 50), slots[0]);
        assertEquals(new FlowLayout.Slot(53, 0, 60), slots[1]);
        assertEquals(new FlowLayout.Slot(0, 1, 70), slots[2]);
        assertEquals(new FlowLayout.Slot(0, 2, 120), slots[3]);
        assertEquals(new FlowLayout.Slot(0, 3, 10), slots[4]);
        for (int i = 0; i < slots.length; i++) {
            assertTrue(slots[i].x() + slots[i].width() <= 120);
            for (int j = i + 1; j < slots.length; j++) {
                boolean apart = slots[i].row() != slots[j].row() || slots[i].x() + slots[i].width() <= slots[j].x();
                assertTrue(apart, i + " overlaps " + j);
            }
        }
    }
}
