package com.daqem.questlines.client.gui.book;

import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Placing the scaled search field; hit-testing and drawing it need a running client. */
class ScaledEditBoxTest {

    private final ScaledEditBox box = new ScaledEditBox(null, 0, 0, 80, 10, Component.literal("Search"));

    @Test
    void startsAtNormalScale() {
        assertEquals(1.0F, box.scale());
        assertEquals(80, box.getWidth());
    }

    @Test
    void atNormalScaleItTakesTheScreenBox() {
        box.place(10, 20, 100, 10, 1.0F);
        assertEquals(1.0F, box.scale());
        assertEquals(10, box.getX());
        assertEquals(20, box.getY());
        assertEquals(100, box.getWidth());
        assertEquals(10, box.getHeight());
    }

    @Test
    void enlargedItWorksInUnscaledUnitsFromItsCorner() {
        box.place(10, 20, 100, 15, 1.5F);
        assertEquals(1.5F, box.scale());
        assertEquals(10, box.getX(), "the top-left corner stays put");
        assertEquals(20, box.getY());
        assertEquals(66, box.getWidth(), "100 screen pixels hold 66 unscaled ones");
        assertEquals(10, box.getHeight());

        box.place(0, 0, 50, 13, 2.0F);
        assertEquals(25, box.getWidth());
        assertEquals(7, box.getHeight(), "the height is rounded");
    }

    @Test
    void neverShrinksBelowOnePixel() {
        box.place(0, 0, 1, 1, 3.0F);
        assertEquals(1, box.getWidth());
        assertEquals(1, box.getHeight());
    }
}
