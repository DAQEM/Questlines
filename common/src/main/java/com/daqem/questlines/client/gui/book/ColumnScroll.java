package com.daqem.questlines.client.gui.book;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Scrolling of a paper column that fills the book page: the quest list and the home page. Drawing happens between
 * {@link #begin} and {@link #end}, clipped to the column and moved up by {@link #offset()}.
 */
final class ColumnScroll {

    private static final int STEP = 14;

    private double scroll;
    private int contentHeight;

    void reset() {
        scroll = 0;
    }

    /** Scrolls by mouse wheel {@code amount}, within the content last drawn in a column {@code view} pixels high. */
    void scroll(double amount, int view) {
        scroll = Math.clamp(scroll - amount * STEP, 0, Math.max(0, contentHeight - view));
    }

    /** Clamps the scroll to the column between {@code top} and {@code bottom} and clips drawing to it. */
    void begin(GuiGraphicsExtractor graphics, BookUi ui, int x0, int top, int x1, int bottom) {
        scroll = Math.clamp(scroll, 0, Math.max(0, contentHeight - (bottom - top)));
        graphics.enableScissor(x0 + 2, top, x1 - 2, bottom);
        ui.clip(x0 + 2, top, x1 - 2, bottom);
    }

    /** How many pixels the content is scrolled up. */
    int offset() {
        return (int) scroll;
    }

    /** Whether the content last drawn is taller than a column {@code view} pixels high, so it shows a scrollbar. */
    boolean overflows(int view) {
        return contentHeight > view;
    }

    /**
     * Scrolls just enough to show the content from {@code from} to {@code to}, measured from the top of the content,
     * with {@code margin} pixels to spare.
     */
    void reveal(int from, int to, int view, int margin) {
        if (from < scroll) {
            scroll = Math.max(0, from - margin);
        } else if (to > scroll + view) {
            scroll = to - view + margin;
        }
    }

    /** Ends the clipping of {@link #begin} and draws the scrollbar for {@code contentHeight} pixels of content. */
    void end(GuiGraphicsExtractor graphics, BookUi ui, int x1, int top, int bottom, int contentHeight) {
        this.contentHeight = contentHeight;
        ui.unclip();
        graphics.disableScissor();
        Scrollbar.render(graphics, x1 - 6, top, bottom, contentHeight, scroll);
    }
}
