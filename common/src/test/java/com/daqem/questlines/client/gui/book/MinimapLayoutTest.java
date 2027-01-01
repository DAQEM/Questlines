package com.daqem.questlines.client.gui.book;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MinimapLayoutTest {

    @Test
    void wideQuestlineFillsTheWidthAndKeepsItsAspect() {
        // 0..800 x 0..100 canvas units with a 50 margin: 900 x 200 -> limited by width.
        MinimapLayout map = MinimapLayout.fit(0, 0, 800, 100, 50, 300, 200, 96, 64);
        assertEquals(96, map.width());
        assertEquals(300, map.x1());
        assertEquals(200, map.y1());
        assertEquals(90.0 / 900.0, map.scale(), 1e-9);
        assertTrue(map.height() < 64);
    }

    @Test
    void tallQuestlineIsLimitedByHeight() {
        MinimapLayout map = MinimapLayout.fit(0, 0, 100, 1000, 0, 100, 100, 96, 64);
        assertEquals(64, map.height());
        assertTrue(map.width() < 96);
    }

    @Test
    void screenAndCanvasCoordinatesRoundTrip() {
        MinimapLayout map = MinimapLayout.fit(-320, 64, 960, 384, 32, 400, 300, 110, 70);
        for (double x : new double[]{-352, 0, 512, 992}) {
            assertEquals(x, map.canvasX(map.mapX(x)), 1e-6);
        }
        for (double y : new double[]{32, 100, 416}) {
            assertEquals(y, map.canvasY(map.mapY(y)), 1e-6);
        }
        // The questline's corners (plus margin) land on the inner edges.
        assertEquals(map.x0() + MinimapLayout.INSET, map.mapX(-352), 1e-6);
        assertEquals(map.y0() + MinimapLayout.INSET, map.mapY(32), 1e-6);
    }

    @Test
    void containsCoversTheBorder() {
        MinimapLayout map = MinimapLayout.fit(0, 0, 100, 100, 0, 200, 200, 50, 50);
        assertTrue(map.contains(map.x0(), map.y0()));
        assertTrue(map.contains(map.x1() - 1, map.y1() - 1));
        assertFalse(map.contains(map.x1(), map.y0()));
        assertFalse(map.contains(map.x0() - 1, map.y0()));
    }
}
