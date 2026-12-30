package com.daqem.questlines.client.gui.packmaker;

import com.daqem.questlines.client.gui.Theme;
import com.daqem.questlines.client.gui.book.QuestCanvas;
import com.daqem.questlines.client.gui.theme.ThemeColor;
import com.daqem.questlines.network.ClientboundPackmakerPacket;
import com.daqem.questlines.network.view.QuestView;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The editor's stats overlay (FEATURES.md §7.5): under each quest, the share of players who reached it that completed
 * it and the median play time from unlock to completion, colored from green (most finish) to red (where players get
 * stuck). Hovering a label shows the counts. Data comes from the server's {@link
 * com.daqem.questlines.engine.QuestStatistics} and is refreshed every 30 seconds while shown.
 */
public final class StatsOverlay {

    private static final long REFRESH_MS = 30_000;
    private static long lastRequest;

    private StatsOverlay() {
    }

    public static void render(GuiGraphicsExtractor graphics, Font font, QuestCanvas canvas, List<QuestView> views, int mouseX, int mouseY) {
        if (!PackmakerClient.statsShown()) {
            return;
        }
        long now = Util.getMillis();
        if (now - lastRequest > REFRESH_MS) {
            lastRequest = now;
            PackmakerClient.requestStats();
        }
        ClientboundPackmakerPacket.Stats all = PackmakerClient.stats();
        if (all != null && !all.enabled()) {
            graphics.text(font, Component.translatable("questlines.stats.disabled"), canvas.x0 + 6, canvas.y0 + 6, Theme.color(ThemeColor.GOLD_DARK), false);
        }
        Component tooltip = null;
        for (QuestView view : views) {
            ClientboundPackmakerPacket.QuestStat stats = PackmakerClient.stats(view.id());
            int sx = (int) canvas.screenX(view.x() * QuestCanvas.GRID);
            int sy = (int) canvas.screenY(view.y() * QuestCanvas.GRID);
            int half = (int) (QuestCanvas.nodeSize(view) * canvas.zoom() / 2);
            String text = label(stats);
            int w = font.width(text) + 4;
            int x0 = sx - w / 2;
            int y0 = sy + half + 2;
            graphics.fill(x0, y0, x0 + w, y0 + 10, Theme.color(ThemeColor.EDITOR_BAR, 0xD0));
            graphics.text(font, text, x0 + 2, y0 + 1, color(stats), false);
            if (stats != null && mouseX >= x0 && mouseX < x0 + w && mouseY >= y0 && mouseY < y0 + 10) {
                tooltip = Component.translatable("questlines.stats.tooltip", stats.completed(), stats.unlocked(), stats.completions(),
                        stats.samples()).withStyle(ChatFormatting.GRAY);
            }
        }
        if (tooltip != null) {
            graphics.setTooltipForNextFrame(font, tooltip, mouseX, mouseY);
        }
    }

    /** "75% · 4m 12s", "0%" or "–" without data. */
    static String label(ClientboundPackmakerPacket.@Nullable QuestStat stats) {
        if (stats == null || stats.unlocked() == 0) {
            return "–";
        }
        String rate = Math.round(stats.rate() * 100) + "%";
        double median = stats.median();
        return median < 0 ? rate : rate + " · " + PackmakerClient.duration(median);
    }

    private static int color(ClientboundPackmakerPacket.@Nullable QuestStat stats) {
        if (stats == null || stats.unlocked() == 0) {
            return Theme.color(ThemeColor.EDITOR_TEXT_MUTED);
        }
        double rate = stats.rate();
        // The editor palette's success, accent and error colors, as in the dialogs' diffs.
        return rate >= 0.66 ? Theme.color(ThemeColor.EDITOR_SUCCESS) : rate >= 0.33 ? Theme.color(ThemeColor.EDITOR_ACCENT) : Theme.color(ThemeColor.EDITOR_ERROR);
    }

    /** Called when the overlay is switched on so the first frame asks for fresh data. */
    public static void resetRefresh() {
        lastRequest = Util.getMillis();
    }
}
