package com.daqem.questlines.client.gui.book;

import com.daqem.questlines.book.Requirement;
import com.daqem.questlines.client.data.ClientQuestData;
import com.daqem.questlines.client.gui.GuiUtil;
import com.daqem.questlines.client.gui.Theme;
import com.daqem.questlines.client.gui.theme.ThemeColor;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.network.view.RequirementView;
import com.daqem.questlines.progress.QuestState;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Draws the canvas minimap: every quest as a small state marker, the dependency lines, the part of the map on screen,
 * and a legend of the markers while the mouse is over it. Placement and clicks stay with {@link QuestCanvas}.
 */
final class MinimapRenderer {

    /**
     * 5x5 minimap markers, one shape per state so the minimap does not rely on color: hollow square (locked), plus
     * (available), round dot (in progress), diamond (rewards to claim), check (done), dash (excluded), cross (failed).
     */
    private static final String[][] MARKERS = {
            {"#####", "#...#", "#...#", "#...#", "#####"},
            {"..#..", "..#..", "#####", "..#..", "..#.."},
            {".###.", "#####", "#####", "#####", ".###."},
            {"..#..", ".###.", "#####", ".###.", "..#.."},
            {"....#", "...##", "#.##.", "###..", ".#..."},
            {".....", ".....", "#####", "#####", "....."},
            {"#...#", ".#.#.", "..#..", ".#.#.", "#...#"},
    };

    private final QuestCanvas canvas;
    private final Font font;

    MinimapRenderer(QuestCanvas canvas, Font font) {
        this.canvas = canvas;
        this.font = font;
    }

    /**
     * Draws the minimap at {@code map}.
     *
     * @param matching quests that match the active filter, or null when nothing is filtered; the rest are faded
     */
    void render(GuiGraphicsExtractor graphics, MinimapLayout map, @Nullable Set<Identifier> matching, @Nullable Identifier selected,
                boolean hoveredMap) {
        graphics.fill(map.x0(), map.y0(), map.x1(), map.y1(), hoveredMap ? Theme.color(ThemeColor.GOLD_DARK) : Theme.color(ThemeColor.PAPER_EDGE));
        graphics.fill(map.x0() + 1, map.y0() + 1, map.x1() - 1, map.y1() - 1, Theme.color(ThemeColor.MINIMAP_BACKGROUND));
        graphics.enableScissor(map.x0() + 1, map.y0() + 1, map.x1() - 1, map.y1() - 1);
        renderEdges(graphics, map);
        renderMarkers(graphics, map, matching, selected);
        renderViewport(graphics, map);
        graphics.disableScissor();
        if (hoveredMap) {
            renderLegend(graphics, map);
        }
    }

    private void renderEdges(GuiGraphicsExtractor graphics, MinimapLayout map) {
        for (QuestView quest : canvas.graph().quests()) {
            for (RequirementView req : quest.requires()) {
                QuestView required = req.kind() == Requirement.Kind.QUESTLINE ? null : canvas.graph().quest(req.target());
                if (required != null) {
                    GuiUtil.line(graphics, (float) map.mapX(required.x() * QuestCanvas.GRID), (float) map.mapY(required.y() * QuestCanvas.GRID),
                            (float) map.mapX(quest.x() * QuestCanvas.GRID), (float) map.mapY(quest.y() * QuestCanvas.GRID), 1,
                            Theme.color(ThemeColor.EDGE_LOCKED));
                }
            }
        }
    }

    private void renderMarkers(GuiGraphicsExtractor graphics, MinimapLayout map, @Nullable Set<Identifier> matching,
                               @Nullable Identifier selected) {
        for (QuestView quest : canvas.graph().quests()) {
            int px = (int) Math.round(map.mapX(quest.x() * QuestCanvas.GRID));
            int py = (int) Math.round(map.mapY(quest.y() * QuestCanvas.GRID));
            QuestState state = ClientQuestData.state(quest.id());
            boolean claimable = state == QuestState.COMPLETED && !quest.autoClaim();
            if (quest.id().equals(selected) || quest.id().equals(canvas.keyboardFocus)) {
                graphics.fill(px - 3, py - 3, px + 4, py + 4, quest.id().equals(selected) ? Theme.color(ThemeColor.GOLD) : Theme.color(ThemeColor.FOCUS));
            }
            marker(graphics, px, py, state, claimable, matching != null && !matching.contains(quest.id()));
        }
    }

    /** Outlines the part of the canvas currently on screen. */
    private void renderViewport(GuiGraphicsExtractor graphics, MinimapLayout map) {
        int vx0 = (int) Math.round(map.mapX(canvas.canvasX(canvas.x0)));
        int vy0 = (int) Math.round(map.mapY(canvas.canvasY(canvas.y0)));
        int vx1 = (int) Math.round(map.mapX(canvas.canvasX(canvas.visibleX1)));
        int vy1 = (int) Math.round(map.mapY(canvas.canvasY(canvas.y1)));
        graphics.fill(vx0, vy0, vx1, vy1, Theme.color(ThemeColor.MINIMAP_VIEWPORT));
        graphics.fill(vx0, vy0, vx1, vy0 + 1, Theme.color(ThemeColor.TEXT_DARK));
        graphics.fill(vx0, vy1 - 1, vx1, vy1, Theme.color(ThemeColor.TEXT_DARK));
        graphics.fill(vx0, vy0, vx0 + 1, vy1, Theme.color(ThemeColor.TEXT_DARK));
        graphics.fill(vx1 - 1, vy0, vx1, vy1, Theme.color(ThemeColor.TEXT_DARK));
    }

    static String[] markerPattern(QuestState state, boolean claimable) {
        return switch (state) {
            case LOCKED -> MARKERS[0];
            case AVAILABLE -> MARKERS[1];
            case ACTIVE -> MARKERS[2];
            case COMPLETED -> claimable ? MARKERS[3] : MARKERS[4];
            case CLAIMED -> MARKERS[4];
            case EXCLUDED -> MARKERS[5];
            case FAILED -> MARKERS[6];
        };
    }

    /** Draws the state marker centered on {@code (cx, cy)}. */
    static void marker(GuiGraphicsExtractor graphics, int cx, int cy, QuestState state, boolean claimable, boolean faded) {
        // Locked rings are too pale to read at this size.
        int color = state == QuestState.LOCKED ? Theme.color(ThemeColor.TEXT_MUTED) : Theme.stateColor(state);
        if (faded) {
            color = GuiUtil.withAlpha(color, 0.3F);
        }
        String[] rows = markerPattern(state, claimable);
        for (int row = 0; row < rows.length; row++) {
            fillRuns(graphics, rows[row], cx - 2, cy - 2 + row, color);
        }
    }

    /** Fills each run of '#' in one marker row as a single rectangle. */
    private static void fillRuns(GuiGraphicsExtractor graphics, String line, int x, int y, int color) {
        int start = -1;
        for (int column = 0; column <= line.length(); column++) {
            boolean on = column < line.length() && line.charAt(column) == '#';
            if (on && start < 0) {
                start = column;
            } else if (!on && start >= 0) {
                graphics.fill(x + start, y, x + column, y + 1, color);
                start = -1;
            }
        }
    }

    /** Explains the minimap markers while the mouse is over the minimap. Only states present in the questline are listed. */
    private void renderLegend(GuiGraphicsExtractor graphics, MinimapLayout map) {
        List<LegendLine> lines = legendLines();
        if (lines.isEmpty()) {
            return;
        }
        int width = 0;
        for (LegendLine line : lines) {
            width = Math.max(width, font.width(Component.translatable(line.key())));
        }
        width += 16;
        int height = lines.size() * 9 + 5;
        int lx1 = map.x1();
        int lx0 = lx1 - width;
        int ly1 = map.y0() - 2;
        int ly0 = ly1 - height;
        graphics.fill(lx0, ly0, lx1, ly1, Theme.color(ThemeColor.PAPER_EDGE));
        graphics.fill(lx0 + 1, ly0 + 1, lx1 - 1, ly1 - 1, Theme.color(ThemeColor.MINIMAP_BACKGROUND));
        int y = ly0 + 3;
        for (LegendLine line : lines) {
            marker(graphics, lx0 + 6, y + 3, line.state(), line.claimable(), false);
            graphics.text(font, Component.translatable(line.key()), lx0 + 12, y, Theme.color(ThemeColor.TEXT_DARK), false);
            y += 9;
        }
    }

    /** One legend line: the marker of a state and the translation key of its name. */
    private record LegendLine(String key, QuestState state, boolean claimable) {
    }

    /** Legend lines in state order, one per state the questline's quests are in, with claimable rewards as their own line. */
    private List<LegendLine> legendLines() {
        Map<String, LegendLine> lines = new LinkedHashMap<>();
        for (QuestState state : QuestState.values()) {
            for (QuestView quest : canvas.graph().quests()) {
                if (ClientQuestData.state(quest.id()) != state) {
                    continue;
                }
                boolean claimable = state == QuestState.COMPLETED && !quest.autoClaim();
                String key = claimable ? "questlines.screen.filter.claimable" : Theme.stateKey(state);
                lines.putIfAbsent(key, new LegendLine(key, state, claimable));
            }
        }
        return List.copyOf(lines.values());
    }
}
