package com.daqem.questlines.client.gui.theme;

import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * Number tokens of a theme: sizes in GUI pixels and on/off switches (0 or 1). The JSON key is the lower-case name.
 */
public enum ThemeMetric {
    /** Width of the book frame around the pages. */
    BORDER(7, 3, 16),
    /** Height of the title band at the top of the book. */
    HEADER(18, 12, 30),
    /** Thickness of dependency lines. */
    EDGE_WIDTH(2, 1, 6),
    /** Thickness of the lines touching the hovered or selected quest. */
    EDGE_HIGHLIGHT_WIDTH(3, 1, 8),
    /** Draw requirements that are not met yet as dashed lines, so they do not rely on color. */
    DASHED_LOCKED_EDGES(0, 0, 1),
    /** Draw the grid on the quest map. */
    GRID(1, 0, 1),
    /** Every n-th grid line is a major line. */
    GRID_MAJOR_EVERY(4, 1, 32),
    /** Shadow under text on sidebar entries and buttons. */
    TEXT_SHADOW(1, 0, 1),
    /** Thickness of the keyboard focus outline. */
    FOCUS_WIDTH(1, 1, 3);

    public final int defaultValue;
    public final int min;
    public final int max;
    public final String key;

    ThemeMetric(int defaultValue, int min, int max) {
        this.defaultValue = defaultValue;
        this.min = min;
        this.max = max;
        this.key = name().toLowerCase(Locale.ROOT);
    }

    public static @Nullable ThemeMetric byKey(String key) {
        for (ThemeMetric metric : values()) {
            if (metric.key.equals(key)) {
                return metric;
            }
        }
        return null;
    }
}
