package com.daqem.questlines.client.gui.book;

import com.daqem.questlines.book.Appearance;
import com.daqem.questlines.client.gui.Theme;
import com.daqem.questlines.client.gui.theme.ThemeColor;
import com.daqem.questlines.client.gui.theme.ThemeMetric;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import org.jetbrains.annotations.Nullable;

/** Draws what lies under the quest graph: the packmaker's background texture and the grid, both following the camera. */
final class CanvasBackdrop {

    private CanvasBackdrop() {
    }

    /** Draws the background texture when there is one, then the grid when the background (or else the theme) asks for it. */
    static void render(GuiGraphicsExtractor graphics, QuestCanvas canvas, Appearance.@Nullable CanvasBackground background) {
        if (background != null) {
            renderTexture(graphics, canvas, background);
        }
        if (background == null ? Theme.flag(ThemeMetric.GRID) : background.grid()) {
            renderGrid(graphics, canvas);
        }
    }

    /**
     * Draws the canvas background texture. Tiles move and zoom with the map, like the grid; a stretched texture covers
     * the canvas and stays put.
     */
    private static void renderTexture(GuiGraphicsExtractor graphics, QuestCanvas canvas, Appearance.CanvasBackground background) {
        int ix0 = canvas.x0 + 2;
        int iy0 = canvas.y0 + 2;
        int ix1 = canvas.x1 - 2;
        int iy1 = canvas.y1 - 2;
        if (background.mode() == Appearance.CanvasBackground.Mode.STRETCH) {
            graphics.blit(GuiPipeline.TEXTURED, background.texture(), ix0, iy0, 0, 0, ix1 - ix0, iy1 - iy0, ix1 - ix0, iy1 - iy0);
            return;
        }
        int tile = Math.max(2, Math.round(background.size() * canvas.zoom()));
        long first = (long) Math.floor(canvas.canvasX(ix0) / background.size());
        long last = (long) Math.ceil(canvas.canvasX(ix1) / background.size());
        long firstRow = (long) Math.floor(canvas.canvasY(iy0) / background.size());
        long lastRow = (long) Math.ceil(canvas.canvasY(iy1) / background.size());
        for (long row = firstRow; row <= lastRow; row++) {
            int ty = (int) Math.round(canvas.screenY(row * background.size()));
            for (long column = first; column <= last; column++) {
                int tx = (int) Math.round(canvas.screenX(column * background.size()));
                graphics.blit(GuiPipeline.TEXTURED, background.texture(), tx, ty, 0, 0, tile, tile, tile, tile);
            }
        }
    }

    private static void renderGrid(GuiGraphicsExtractor graphics, QuestCanvas canvas) {
        int major = Theme.metric(ThemeMetric.GRID_MAJOR_EVERY);
        long first = (long) Math.floor(canvas.canvasX(canvas.x0) / QuestCanvas.GRID);
        long last = (long) Math.ceil(canvas.canvasX(canvas.x1) / QuestCanvas.GRID);
        for (long i = first; i <= last; i++) {
            int x = (int) Math.round(canvas.screenX(i * QuestCanvas.GRID));
            graphics.fill(x, canvas.y0, x + 1, canvas.y1, lineColor(i, major));
        }
        first = (long) Math.floor(canvas.canvasY(canvas.y0) / QuestCanvas.GRID);
        last = (long) Math.ceil(canvas.canvasY(canvas.y1) / QuestCanvas.GRID);
        for (long i = first; i <= last; i++) {
            int y = (int) Math.round(canvas.screenY(i * QuestCanvas.GRID));
            graphics.fill(canvas.x0, y, canvas.x1, y + 1, lineColor(i, major));
        }
    }

    private static int lineColor(long index, int major) {
        return Math.floorMod(index, major) == 0 ? Theme.color(ThemeColor.GRID_MAJOR) : Theme.color(ThemeColor.GRID_MINOR);
    }
}
