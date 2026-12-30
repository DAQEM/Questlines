package com.daqem.questlines.client.gui.book;

/**
 * Lays out a row of controls that may wrap, such as the canvas toolbar at a large text scale: items go left to right
 * and start a new row when the next one would pass the available width, so they never overlap. An item wider than
 * the whole width gets a row of its own and is shrunk to fit (its owner shortens the label).
 */
public final class FlowLayout {

    /** Place of one item: x offset from the start of its row, its row (0 is the first) and its width after shrinking. */
    public record Slot(int x, int row, int width) {
    }

    private FlowLayout() {
    }

    public static Slot[] flow(int[] widths, int gap, int maxWidth) {
        Slot[] slots = new Slot[widths.length];
        int row = 0;
        int x = 0;
        for (int i = 0; i < widths.length; i++) {
            int width = Math.min(widths[i], Math.max(1, maxWidth));
            if (x > 0 && x + width > maxWidth) {
                row++;
                x = 0;
            }
            slots[i] = new Slot(x, row, width);
            x += width + gap;
        }
        return slots;
    }

    /** Number of rows a {@link #flow} result uses. */
    public static int rows(Slot[] slots) {
        int rows = 0;
        for (Slot slot : slots) {
            rows = Math.max(rows, slot.row() + 1);
        }
        return rows;
    }
}
