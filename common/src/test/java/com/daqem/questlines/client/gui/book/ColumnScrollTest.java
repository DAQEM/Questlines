package com.daqem.questlines.client.gui.book;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

class ColumnScrollTest {

    @Test
    void revealScrollsDownJustEnoughToShowTheEnd() {
        ColumnScroll scroll = new ColumnScroll();
        scroll.reveal(250, 272, 100, 3);
        assertEquals(175, scroll.offset(), "272 - 100 + 3");
    }

    @Test
    void revealScrollsUpToTheStart() {
        ColumnScroll scroll = new ColumnScroll();
        scroll.reveal(250, 272, 100, 3);
        scroll.reveal(40, 62, 100, 3);
        assertEquals(37, scroll.offset());
        scroll.reveal(1, 20, 100, 3);
        assertEquals(0, scroll.offset(), "Never above the top");
    }

    @Test
    void revealLeavesAVisibleSpanAlone() {
        ColumnScroll scroll = new ColumnScroll();
        scroll.reveal(250, 272, 100, 3);
        scroll.reveal(200, 240, 100, 3);
        assertEquals(175, scroll.offset());
    }

    @Test
    void cannotScrollWithoutContent() {
        ColumnScroll scroll = new ColumnScroll();
        scroll.scroll(-5, 100);
        assertEquals(0, scroll.offset());
        assertFalse(scroll.overflows(100));
        scroll.reveal(250, 272, 100, 3);
        scroll.reset();
        assertEquals(0, scroll.offset());
    }
}
