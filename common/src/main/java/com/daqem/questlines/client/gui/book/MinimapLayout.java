package com.daqem.questlines.client.gui.book;

/**
 * Where the minimap sits on screen and how canvas coordinates map onto it. The questline's bounds (plus a margin) are
 * scaled to fit a box of at most {@code maxWidth} by {@code maxHeight}, anchored at its bottom-right corner. Pure math,
 * so it is unit tested.
 *
 * @param x0     left edge on screen, including the 1px border
 * @param y0     top edge on screen, including the 1px border
 * @param width  total width including the border
 * @param height total height including the border
 * @param minX   canvas coordinate shown at the left inner edge
 * @param minY   canvas coordinate shown at the top inner edge
 * @param scale  screen pixels per canvas unit
 */
record MinimapLayout(int x0, int y0, int width, int height, double minX, double minY, double scale) {

    static final int INSET = 3;

    static MinimapLayout fit(double minX, double minY, double maxX, double maxY, double margin, int right, int bottom,
                             int maxWidth, int maxHeight) {
        double spanX = Math.max(1, maxX - minX + margin * 2);
        double spanY = Math.max(1, maxY - minY + margin * 2);
        double scale = Math.min((maxWidth - INSET * 2) / spanX, (maxHeight - INSET * 2) / spanY);
        // The small epsilon keeps exact fits (52.0000001) from rounding up a pixel.
        int width = (int) Math.ceil(spanX * scale - 1e-6) + INSET * 2;
        int height = (int) Math.ceil(spanY * scale - 1e-6) + INSET * 2;
        return new MinimapLayout(right - width, bottom - height, width, height, minX - margin, minY - margin, scale);
    }

    int x1() {
        return x0 + width;
    }

    int y1() {
        return y0 + height;
    }

    double mapX(double canvasX) {
        return x0 + INSET + (canvasX - minX) * scale;
    }

    double mapY(double canvasY) {
        return y0 + INSET + (canvasY - minY) * scale;
    }

    double canvasX(double screenX) {
        return minX + (screenX - x0 - INSET) / scale;
    }

    double canvasY(double screenY) {
        return minY + (screenY - y0 - INSET) / scale;
    }

    boolean contains(double x, double y) {
        return x >= x0 && x < x1() && y >= y0 && y < y1();
    }
}
