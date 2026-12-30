package com.daqem.questlines.client.gui.book;

import com.daqem.questlines.client.data.ClientQuestData;
import com.daqem.questlines.client.gui.GuiUtil;
import com.daqem.questlines.client.gui.Theme;
import com.daqem.questlines.client.gui.theme.ThemeColor;
import com.daqem.questlines.client.gui.theme.ThemeMetric;
import com.daqem.questlines.client.gui.theme.ThemeSprite;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.progress.QuestState;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/**
 * Draws the quest graph in canvas space (grid units times {@link QuestCanvas#GRID}): one quest node with its state ring,
 * icon and badges, or one dependency arrow between two nodes.
 */
final class QuestNodeRenderer {

    /** How the quest filter marks a node: drawn as usual, faded out, or ringed as a search match. */
    enum FilterMark { NONE, DIMMED, MATCHED }

    /**
     * How one node is drawn this frame.
     *
     * @param playerView    whether the node shows the player's state; false in the editor, which draws every node as active
     * @param keyboardFocus whether the arrow keys are on this quest, drawn as corner brackets
     * @param isNew         whether the quest gets the "not looked at yet" dot
     */
    record Look(boolean playerView, boolean hovered, boolean selected, boolean keyboardFocus, boolean isNew, FilterMark filter) {
    }

    /** A node placed on the canvas: its center, top-left corner and size, all in canvas pixels. */
    private record Placed(QuestView quest, QuestState state, float cx, float cy, int x, int y, int size) {

        boolean claimable() {
            return state == QuestState.COMPLETED && !quest.autoClaim();
        }
    }

    private final Font font;

    QuestNodeRenderer(Font font) {
        this.font = font;
    }

    /** Draws the arrow from a required quest to the quest that needs it, stopping at both node edges. */
    void renderEdge(GuiGraphicsExtractor graphics, QuestView from, QuestView to, boolean requirementMet, boolean highlighted,
                    boolean faded) {
        float fx = from.x() * QuestCanvas.GRID;
        float fy = from.y() * QuestCanvas.GRID;
        float tx = to.x() * QuestCanvas.GRID;
        float ty = to.y() * QuestCanvas.GRID;
        float dx = tx - fx;
        float dy = ty - fy;
        float length = (float) Math.sqrt(dx * dx + dy * dy);
        float fromRadius = QuestCanvas.nodeSize(from) / 2.0F / Theme.shapeScale(from.shape()) + 1;
        float toRadius = QuestCanvas.nodeSize(to) / 2.0F / Theme.shapeScale(to.shape()) + 2;
        if (length <= fromRadius + toRadius + 2) {
            return;
        }
        float ux = dx / length;
        float uy = dy / length;
        float sx = fx + ux * fromRadius;
        float sy = fy + uy * fromRadius;
        float ex = tx - ux * toRadius;
        float ey = ty - uy * toRadius;

        int color = edgeColor(to, requirementMet, highlighted, faded);
        int thickness = Theme.metric(highlighted ? ThemeMetric.EDGE_HIGHLIGHT_WIDTH : ThemeMetric.EDGE_WIDTH);
        float lx = ex - ux * 4;
        float ly = ey - uy * 4;
        if (!requirementMet && Theme.flag(ThemeMetric.DASHED_LOCKED_EDGES)) {
            // Dashes mark requirements that are not met yet without relying on color.
            float dashLength = (float) Math.sqrt((lx - sx) * (lx - sx) + (ly - sy) * (ly - sy));
            for (float t = 0; t < dashLength; t += 8) {
                float end = Math.min(dashLength, t + 5);
                GuiUtil.line(graphics, sx + ux * t, sy + uy * t, sx + ux * end, sy + uy * end, thickness, color);
            }
        } else {
            GuiUtil.line(graphics, sx, sy, lx, ly, thickness, color);
        }
        GuiUtil.arrowHead(graphics, sx, sy, ex, ey, Math.max(3, thickness), color);
    }

    private static int edgeColor(QuestView to, boolean requirementMet, boolean highlighted, boolean faded) {
        QuestState toState = ClientQuestData.state(to.id());
        int color;
        if (highlighted) {
            color = Theme.color(ThemeColor.EDGE_HIGHLIGHT);
        } else if (!requirementMet) {
            color = Theme.color(ThemeColor.EDGE_LOCKED);
        } else if (toState.isDone()) {
            color = Theme.color(ThemeColor.EDGE_DONE);
        } else {
            color = Theme.color(ThemeColor.EDGE_ACTIVE);
        }
        return faded && !highlighted ? GuiUtil.withAlpha(color, 0.3F) : color;
    }

    /** Draws one quest node; {@code time} drives the pulsing glow and the bobbing badges. */
    void renderNode(GuiGraphicsExtractor graphics, QuestView quest, long time, Look look) {
        QuestState state = look.playerView() ? ClientQuestData.state(quest.id()) : QuestState.ACTIVE;
        float cx = quest.x() * QuestCanvas.GRID;
        float cy = quest.y() * QuestCanvas.GRID;
        int size = QuestCanvas.nodeSize(quest) + (look.hovered() ? 2 : 0);
        Placed node = new Placed(quest, state, cx, cy, Math.round(cx - size / 2.0F), Math.round(cy - size / 2.0F), size);

        renderHalo(graphics, node, time, look);
        renderBody(graphics, node, look.hovered());
        // Every state has its own badge, so state never depends on the ring color alone.
        if (look.playerView()) {
            renderBadge(graphics, node, time);
        }
        if (state == QuestState.ACTIVE) {
            renderProgress(graphics, node);
        }
        if (look.keyboardFocus()) {
            renderFocusBrackets(graphics, node);
        }
        if (look.isNew()) {
            QuestBookScreen.newDot(graphics, node.x() - 1, node.y() - 1);
        }
        if (look.filter() == FilterMark.DIMMED) {
            // Fade non-matching quests into the paper so the matches stand out.
            int fade = Math.round(size * 1.5F);
            blitCentered(graphics, Theme.shapeFill(quest.shape()), node, fade, Theme.color(ThemeColor.CANVAS_FADE));
        }
    }

    /** What is drawn behind the node: the pulsing glow of claimable rewards and the search and selection rings. */
    private static void renderHalo(GuiGraphicsExtractor graphics, Placed node, long time, Look look) {
        if (node.claimable()) {
            float pulse = 0.55F + 0.35F * (float) Math.sin(time / 300.0);
            int glow = Math.round(node.size() * 2.0F);
            blitCentered(graphics, Theme.sprite(ThemeSprite.GLOW), node, glow, GuiUtil.withAlpha(Theme.color(ThemeColor.GOLD), pulse));
        }
        if (look.filter() == FilterMark.MATCHED && !look.selected()) {
            blitCentered(graphics, Theme.shapeFrame(node.quest().shape()), node, node.size() + 6, Theme.color(ThemeColor.EDGE_HIGHLIGHT));
        }
        if (look.selected()) {
            blitCentered(graphics, Theme.shapeFrame(node.quest().shape()), node, node.size() + 6, Theme.color(ThemeColor.GOLD));
        }
    }

    /** The node shape filled and ringed in its state colors, with the quest icon on top. */
    private void renderBody(GuiGraphicsExtractor graphics, Placed node, boolean hovered) {
        QuestView quest = node.quest();
        int fill = Theme.stateFill(node.state());
        if (hovered) {
            fill = GuiUtil.lighten(fill, 0.4F);
        }
        graphics.blitSprite(GuiPipeline.TEXTURED, Theme.shapeFill(quest.shape()), node.x(), node.y(), node.size(), node.size(), fill);
        graphics.blitSprite(GuiPipeline.TEXTURED, Theme.shapeFrame(quest.shape()), node.x(), node.y(), node.size(), node.size(),
                Theme.stateColor(node.state()));

        ItemStack icon = GuiUtil.icon(quest.icon());
        if (!icon.isEmpty()) {
            GuiUtil.item(graphics, icon, node.cx(), node.cy(), Math.max(0.5F, quest.size()));
        } else {
            graphics.centeredText(font, "?", Math.round(node.cx()), Math.round(node.cy() - 4), Theme.color(ThemeColor.TEXT_MUTED));
        }
        if (node.state() == QuestState.LOCKED || node.state() == QuestState.EXCLUDED) {
            // Dim the icon by drawing a translucent fill over it.
            graphics.blitSprite(GuiPipeline.TEXTURED, Theme.shapeFill(quest.shape()), node.x(), node.y(), node.size(), node.size(),
                    GuiUtil.withAlpha(Theme.stateFill(node.state()), 0.55F));
        }
    }

    /** Badges that ask for action (available, claimable) bob at the top right; the others sit at the bottom right. */
    private static void renderBadge(GuiGraphicsExtractor graphics, Placed node, long time) {
        ThemeSprite badge = Theme.badge(node.state(), node.claimable());
        int x = node.x() + node.size() - 8;
        if (node.claimable() || node.state() == QuestState.AVAILABLE) {
            int bob = Math.round((float) Math.sin(time / 180.0) * 1.5F);
            graphics.blitSprite(GuiPipeline.TEXTURED, Theme.sprite(badge), x, node.y() - 2 + bob, 9, 9);
        } else {
            graphics.blitSprite(GuiPipeline.TEXTURED, Theme.sprite(badge), x, node.y() + node.size() - 9, 9, 9);
        }
    }

    private static void renderProgress(GuiGraphicsExtractor graphics, Placed node) {
        float progress = QuestCanvas.progress(node.quest());
        if (progress > 0) {
            int barWidth = Math.max(8, node.size() - 6);
            GuiUtil.progressBar(graphics, Math.round(node.cx() - barWidth / 2.0F), node.y() + node.size() + 1, barWidth, 2, progress,
                    Theme.color(ThemeColor.BAR_BACKGROUND), Theme.color(ThemeColor.BAR_FILL));
        }
    }

    /** Corner brackets around the node, so the keyboard focus reads as a cursor and not as another state ring. */
    private static void renderFocusBrackets(GuiGraphicsExtractor graphics, Placed node) {
        int pad = 4;
        int w = Theme.metric(ThemeMetric.FOCUS_WIDTH);
        int color = Theme.color(ThemeColor.FOCUS);
        int fx0 = node.x() - pad;
        int fy0 = node.y() - pad;
        int fx1 = node.x() + node.size() + pad;
        int fy1 = node.y() + node.size() + pad;
        int arm = Math.max(4, node.size() / 3);
        graphics.fill(fx0, fy0, fx0 + arm, fy0 + w, color);
        graphics.fill(fx0, fy0, fx0 + w, fy0 + arm, color);
        graphics.fill(fx1 - arm, fy0, fx1, fy0 + w, color);
        graphics.fill(fx1 - w, fy0, fx1, fy0 + arm, color);
        graphics.fill(fx0, fy1 - w, fx0 + arm, fy1, color);
        graphics.fill(fx0, fy1 - arm, fx0 + w, fy1, color);
        graphics.fill(fx1 - arm, fy1 - w, fx1, fy1, color);
        graphics.fill(fx1 - w, fy1 - arm, fx1, fy1, color);
    }

    /** Blits a square sprite of side {@code side} centered on the node. */
    private static void blitCentered(GuiGraphicsExtractor graphics, Identifier sprite, Placed node, int side,
                                     int color) {
        graphics.blitSprite(GuiPipeline.TEXTURED, sprite, Math.round(node.cx() - side / 2.0F), Math.round(node.cy() - side / 2.0F),
                side, side, color);
    }
}
