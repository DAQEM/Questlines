package com.daqem.questlines.client.gui.book;

import com.daqem.questlines.client.gui.Theme;
import com.daqem.questlines.client.gui.theme.ThemeColor;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.jetbrains.annotations.Nullable;

/** The thin scrollbars of the book's scrolling columns, its sidebar and the editor's inspector. */
public final class Scrollbar {

    /**
     * How a scrollbar looks: its colors and how far track and thumb stay inside their range at both ends.
     *
     * @param track the color of the track, or null for no track
     */
    record Style(int inset, @Nullable ThemeColor track, ThemeColor thumb) {
    }

    /** The book's paper columns: details, list view and home page. */
    static final Style PAPER = new Style(2, ThemeColor.PAPER_LINE, ThemeColor.PAPER_EDGE);
    /** The questline sidebar. */
    static final Style SIDEBAR = new Style(1, ThemeColor.SCROLL_TRACK, ThemeColor.SCROLL_THUMB);
    /** The editor's inspector: a thumb only. */
    public static final Style EDITOR = new Style(0, null, ThemeColor.EDITOR_SCROLL_THUMB);

    private Scrollbar() {
    }

    /** A {@link #PAPER} scrollbar; see {@link #render(GuiGraphicsExtractor, Style, int, int, int, int, double)}. */
    public static void render(GuiGraphicsExtractor graphics, int x, int top, int bottom, int contentHeight, double scroll) {
        render(graphics, PAPER, x, top, bottom, contentHeight, scroll);
    }

    /**
     * Draws a two pixel wide track and thumb at {@code x}, between {@code top} and {@code bottom}; nothing when the
     * content fits.
     *
     * @param scroll how far the content is scrolled down, in pixels
     */
    public static void render(GuiGraphicsExtractor graphics, Style style, int x, int top, int bottom, int contentHeight, double scroll) {
        int view = bottom - top;
        if (contentHeight <= view) {
            return;
        }
        int thumb = thumbLength(view, contentHeight);
        int thumbY = thumbTop(top, view, contentHeight, scroll);
        if (style.track() != null) {
            graphics.fill(x, top + style.inset(), x + 2, bottom - style.inset(), Theme.color(style.track()));
        }
        graphics.fill(x, thumbY + style.inset(), x + 2, thumbY + thumb - style.inset(), Theme.color(style.thumb()));
    }

    /** The thumb's length: the visible share of the content, at least 12 pixels. */
    static int thumbLength(int view, int contentHeight) {
        return Math.max(12, view * view / contentHeight);
    }

    /** Where the thumb starts, so it reaches {@code top + view} at the end of the content. */
    static int thumbTop(int top, int view, int contentHeight, double scroll) {
        return top + (int) ((view - thumbLength(view, contentHeight)) * (scroll / Math.max(1, contentHeight - view)));
    }
}
