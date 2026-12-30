package com.daqem.questlines.client.gui.book;

import java.util.Arrays;

/**
 * Places the state filter chips along the top of the canvas. With labels they stay on one row when they fit; with
 * enlarged text they may wrap into up to {@code maxRows} rows instead; otherwise they shrink to badge-only dots. Pure
 * math, so it is unit tested.
 *
 * @param slots   x offset, row (0 is the top row) and width of each chip
 * @param compact whether the chips show only their badges
 */
record ChipLayout(FlowLayout.Slot[] slots, boolean compact) {

    /**
     * @param labelWidths width of each chip with its label
     * @param dotWidth    width of a badge-only chip
     * @param gap         space between chips
     * @param maxWidth    width available from the first chip to the right edge
     * @param wrap        whether labelled chips may take more than one row (only with enlarged text)
     * @param maxRows     most rows labelled chips may take when wrapping
     */
    static ChipLayout place(int[] labelWidths, int dotWidth, int gap, int maxWidth, boolean wrap, int maxRows) {
        int full = 0;
        for (int width : labelWidths) {
            full += width + gap;
        }
        if (full <= maxWidth || wrap) {
            FlowLayout.Slot[] slots = FlowLayout.flow(labelWidths, gap, maxWidth);
            if (full <= maxWidth || FlowLayout.rows(slots) <= maxRows && fitsWhole(slots, labelWidths)) {
                return new ChipLayout(slots, false);
            }
        }
        int[] dots = new int[labelWidths.length];
        Arrays.fill(dots, dotWidth);
        return new ChipLayout(FlowLayout.flow(dots, gap, maxWidth), true);
    }

    /** Whether no chip had to be shrunk, so every label shows whole. */
    private static boolean fitsWhole(FlowLayout.Slot[] slots, int[] widths) {
        for (int i = 0; i < slots.length; i++) {
            if (slots[i].width() < widths[i]) {
                return false;
            }
        }
        return true;
    }

    int rows() {
        return FlowLayout.rows(slots);
    }
}
