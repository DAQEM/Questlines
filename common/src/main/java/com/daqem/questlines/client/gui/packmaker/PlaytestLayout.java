package com.daqem.questlines.client.gui.packmaker;

import com.daqem.questlines.client.gui.book.FlowLayout;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Where the playtest controls go on the canvas: the bar with "Leave playtest" and "Reset all" sits at the left, just
 * above the canvas toolbar (or at the bottom of the canvas when there is no toolbar), its buttons wrapping into rows
 * that grow upwards like the toolbar's; the box with the selected quest's controls sits above the bar. Both keep left of
 * the detail panel and of every obstacle (the Edit button, the minimap) whose height they reach. Pure math, so it is
 * unit tested.
 *
 * @param buttons     {x, y, width} of each bar button, in the order given
 * @param height      height of the bar buttons
 * @param barTop      top edge of the bar
 * @param banner      {x, y, width} of the space for the banner text right of the last button, width 0 when none
 * @param box         {x0, y0, x1, y1} of the selected quest's box, or null when there is no room (or no quest)
 */
public record PlaytestLayout(int[][] buttons, int height, int barTop, int[] banner, int @Nullable [] box) {

    /** Space between the bar buttons, as in the toolbar. */
    static final int GAP = 3;
    /** Space kept between the controls and an obstacle. */
    static final int MARGIN = 3;

    /**
     * @param x          left edge of the bar and the box
     * @param top        highest the box may reach (below the filter chips)
     * @param bottom     bottom edge of the bar: just above the toolbar's top row, or the canvas bottom inset
     * @param right      rightmost the controls may reach: left of the detail panel
     * @param widths     preferred width of each bar button
     * @param height     height of a bar button
     * @param boxWidth   preferred width of the quest box, or 0 for no box
     * @param boxHeight  height of the quest box
     * @param minBox     narrowest the quest box may get before it is left out
     * @param obstacles  {x0, y0, x1, y1} rectangles the controls must keep clear of
     */
    static PlaytestLayout place(int x, int top, int bottom, int right, int[] widths, int height, int boxWidth, int boxHeight, int minBox,
                                List<int[]> obstacles) {
        int limit = right;
        FlowLayout.Slot[] slots = FlowLayout.flow(widths, GAP, limit - x);
        // A tighter limit can only add rows, which can bring more obstacles into reach; settle in a few rounds.
        for (int round = 0; round < 8; round++) {
            int rows = FlowLayout.rows(slots);
            int barTop = bottom - rows * height - (rows - 1) * GAP;
            int tightened = Math.min(right, leftOf(obstacles, x, barTop, bottom));
            if (tightened >= limit) {
                break;
            }
            limit = tightened;
            slots = FlowLayout.flow(widths, GAP, limit - x);
        }
        int rows = FlowLayout.rows(slots);
        int barTop = bottom - rows * height - (rows - 1) * GAP;
        int[][] buttons = new int[slots.length][];
        for (int i = 0; i < slots.length; i++) {
            buttons[i] = new int[]{x + slots[i].x(), bottom - height - slots[i].row() * (height + GAP), slots[i].width()};
        }
        int[] banner = new int[]{0, 0, 0};
        if (buttons.length > 0) {
            int[] last = buttons[buttons.length - 1];
            int bannerX = last[0] + last[2] + GAP + 1;
            banner = new int[]{bannerX, last[1], Math.max(0, limit - bannerX)};
        }

        int @Nullable [] box = null;
        if (boxWidth > 0) {
            int boxBottom = barTop - 4;
            int boxTop = boxBottom - boxHeight;
            int boxX1 = Math.min(x + boxWidth, Math.min(right, leftOf(obstacles, x, boxTop, boxBottom)));
            if (boxTop >= top && boxX1 - x >= minBox) {
                box = new int[]{x, boxTop, boxX1, boxBottom};
            }
        }
        return new PlaytestLayout(buttons, height, barTop, banner, box);
    }

    /** Rightmost edge that stays {@link #MARGIN} left of every obstacle reaching into the band from y0 to y1 right of x. */
    private static int leftOf(List<int[]> obstacles, int x, int y0, int y1) {
        int limit = Integer.MAX_VALUE;
        for (int[] o : obstacles) {
            if (o[1] < y1 && o[3] > y0 && o[2] > x) {
                limit = Math.min(limit, o[0] - MARGIN);
            }
        }
        return limit;
    }

    /** Every control rectangle {x0, y0, x1, y1}: the bar buttons, the banner when it shows, and the quest box. */
    List<int[]> rectangles(int minBanner) {
        List<int[]> out = new ArrayList<>();
        for (int[] b : buttons) {
            out.add(new int[]{b[0], b[1], b[0] + b[2], b[1] + height});
        }
        if (banner[2] > minBanner) {
            out.add(new int[]{banner[0] - 2, banner[1], banner[0] + banner[2], banner[1] + height});
        }
        if (box != null) {
            out.add(box);
        }
        return out;
    }

    /** Whether two rectangles {x0, y0, x1, y1} share any pixel. */
    public static boolean intersects(int[] a, int[] b) {
        return a[0] < b[2] && b[0] < a[2] && a[1] < b[3] && b[1] < a[3];
    }
}
