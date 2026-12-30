package com.daqem.questlines.client.config;

import com.daqem.uilib.gui.hud.HudPlacement;

/**
 * Screen anchor the pinned quests tracker is attached to. Maps 1:1 to UILib's {@link HudPlacement.Anchor} grid.
 */
public enum HudAnchor {
    TOP_LEFT(HudPlacement.Anchor.START, HudPlacement.Anchor.START),
    TOP_CENTER(HudPlacement.Anchor.CENTER, HudPlacement.Anchor.START),
    TOP_RIGHT(HudPlacement.Anchor.END, HudPlacement.Anchor.START),
    CENTER_LEFT(HudPlacement.Anchor.START, HudPlacement.Anchor.CENTER),
    CENTER(HudPlacement.Anchor.CENTER, HudPlacement.Anchor.CENTER),
    CENTER_RIGHT(HudPlacement.Anchor.END, HudPlacement.Anchor.CENTER),
    BOTTOM_LEFT(HudPlacement.Anchor.START, HudPlacement.Anchor.END),
    BOTTOM_CENTER(HudPlacement.Anchor.CENTER, HudPlacement.Anchor.END),
    BOTTOM_RIGHT(HudPlacement.Anchor.END, HudPlacement.Anchor.END);

    private final HudPlacement.Anchor horizontal;
    private final HudPlacement.Anchor vertical;

    HudAnchor(HudPlacement.Anchor horizontal, HudPlacement.Anchor vertical) {
        this.horizontal = horizontal;
        this.vertical = vertical;
    }

    public HudPlacement.Anchor horizontal() {
        return horizontal;
    }

    public HudPlacement.Anchor vertical() {
        return vertical;
    }

    public boolean isRight() {
        return horizontal == HudPlacement.Anchor.END;
    }

    public boolean isBottom() {
        return vertical == HudPlacement.Anchor.END;
    }

    public static HudAnchor from(HudPlacement.Anchor horizontal, HudPlacement.Anchor vertical) {
        for (HudAnchor anchor : values()) {
            if (anchor.horizontal == horizontal && anchor.vertical == vertical) {
                return anchor;
            }
        }
        return TOP_RIGHT;
    }
}
