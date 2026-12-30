package com.daqem.questlines.client.config;

import com.daqem.uilib.gui.hud.HudPlacement;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HudAnchorTest {

    @Test
    void mapsAllNineAnchorsLosslesslyToAndFromUiLib() {
        for (HudPlacement.Anchor h : HudPlacement.Anchor.values()) {
            for (HudPlacement.Anchor v : HudPlacement.Anchor.values()) {
                HudAnchor anchor = HudAnchor.from(h, v);
                assertEquals(h, anchor.horizontal());
                assertEquals(v, anchor.vertical());
            }
        }
        assertEquals(9, HudAnchor.values().length);
    }

    @Test
    void preservesCornerEdgeHelpers() {
        assertFalse(HudAnchor.TOP_LEFT.isRight());
        assertFalse(HudAnchor.TOP_LEFT.isBottom());
        assertTrue(HudAnchor.TOP_RIGHT.isRight());
        assertFalse(HudAnchor.TOP_RIGHT.isBottom());
        assertFalse(HudAnchor.BOTTOM_LEFT.isRight());
        assertTrue(HudAnchor.BOTTOM_LEFT.isBottom());
        assertTrue(HudAnchor.BOTTOM_RIGHT.isRight());
        assertTrue(HudAnchor.BOTTOM_RIGHT.isBottom());
        assertTrue(HudAnchor.CENTER_RIGHT.isRight());
        assertTrue(HudAnchor.BOTTOM_CENTER.isBottom());
        assertFalse(HudAnchor.CENTER.isRight());
        assertFalse(HudAnchor.CENTER.isBottom());
    }
}
