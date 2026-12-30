package com.daqem.questlines.client.gui.book;

import com.daqem.questlines.client.gui.theme.ThemeDefinition;
import com.daqem.questlines.client.gui.theme.ThemeMetric;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Where the book's frame, sidebar and canvas sit: centred in the window, at most 600 by 360, with the frame width and
 * title band height of the theme the layout was made for.
 */
final class BookFrame {

    private static final int MAX_WIDTH = 600;
    private static final int MAX_HEIGHT = 360;

    /** Frame width and title band height, from the theme the layout was made for. */
    int border = 7;
    int header = 18;
    private @Nullable Identifier theme;

    int left;
    int top;
    int right;
    int bottom;
    int sideX0;
    int sideY0;
    int sideX1;
    int sideY1;
    /** Width of the detail panel when it is open. */
    int panelWidth;

    /** Places the frame, sidebar and canvas for the window size and the frame metrics. */
    void place(int screenWidth, int screenHeight, QuestCanvas canvas) {
        int width = Math.min(screenWidth - 12, MAX_WIDTH);
        int height = Math.min(screenHeight - 12, MAX_HEIGHT);
        left = (screenWidth - width) / 2;
        top = (screenHeight - height) / 2;
        right = left + width;
        bottom = top + height;

        int contentTop = top + border + header;
        int contentBottom = bottom - border;
        int sideWidth = Math.clamp(width / 4, 100, 132);
        sideX0 = left + border;
        sideY0 = contentTop;
        sideX1 = sideX0 + sideWidth;
        sideY1 = contentBottom;

        int canvasX0 = sideX1 + 3;
        int canvasX1 = right - border;
        panelWidth = Math.min(184, (canvasX1 - canvasX0) * 11 / 20);
        int visibleX1 = canvas.visibleX1;
        boolean panelCovering = canvas.visibleX1 < canvas.x1;
        canvas.setBounds(canvasX0, contentTop, canvasX1, contentBottom);
        if (panelCovering && visibleX1 != 0) {
            canvas.visibleX1 = canvas.x1 - panelWidth;
        }
    }

    /** Whether the layout was made for this theme. */
    boolean madeFor(ThemeDefinition theme) {
        return theme.id().equals(this.theme);
    }

    /** Takes the frame metrics of the theme; returns whether the border or header size changed. */
    boolean applyTheme(ThemeDefinition theme) {
        int oldBorder = border;
        int oldHeader = header;
        this.theme = theme.id();
        border = theme.metric(ThemeMetric.BORDER);
        header = theme.metric(ThemeMetric.HEADER);
        return oldBorder != border || oldHeader != header;
    }
}
