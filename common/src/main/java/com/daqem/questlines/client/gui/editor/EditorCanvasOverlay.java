package com.daqem.questlines.client.gui.editor;

import com.daqem.questlines.client.BookKeys;
import com.daqem.questlines.client.gui.GuiUtil;
import com.daqem.questlines.client.gui.Theme;
import com.daqem.questlines.client.gui.book.QuestCanvas;
import com.daqem.questlines.client.gui.packmaker.StatsOverlay;
import com.daqem.questlines.client.gui.theme.ThemeColor;
import com.daqem.questlines.client.gui.theme.ThemeSprite;
import com.daqem.questlines.network.ClientboundEditorPacket;
import com.daqem.questlines.network.view.QuestView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.List;
import java.util.Set;

/**
 * What the editor draws over the quest graph: error badges, the selections of other editors and their legend, the
 * stats overlay, the drag in progress, an empty-questline hint and the shortcut hint along the bottom.
 */
final class EditorCanvasOverlay {

    private final EditorScreen screen;
    private final EditorCanvasInput input;
    private final Font font = Minecraft.getInstance().font;

    EditorCanvasOverlay(EditorScreen screen, EditorCanvasInput input) {
        this.screen = screen;
        this.input = input;
    }

    void render(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        QuestCanvas canvas = screen.canvas;
        List<QuestView> views = screen.navigation.views();
        graphics.enableScissor(canvas.x0 + 2, canvas.y0 + 2, canvas.x1 - 2, canvas.y1 - 2);
        errorBadges(graphics, views);
        otherSelections(graphics, views);
        StatsOverlay.render(graphics, font, canvas, views, mouseX, mouseY);
        input.renderDrag(graphics, mouseX, mouseY);
        if (views.isEmpty()) {
            graphics.centeredText(font, Component.translatable("questlines.editor.empty"), (canvas.x0 + canvas.x1) / 2,
                    (canvas.y0 + canvas.y1) / 2 - 4, Theme.color(ThemeColor.EDITOR_TEXT_MUTED));
        }
        otherEditorsLegend(graphics);
        graphics.disableScissor();
        Component hint = Component.translatable("questlines.editor.hint", BookKeys.EDITOR_UNDO.label(), BookKeys.EDITOR_REDO.label(),
                BookKeys.EDITOR_PUBLISH.label());
        graphics.text(font, GuiUtil.ellipsize(font, hint, canvas.x1 - canvas.x0 - 8), canvas.x0 + 4, canvas.y1 - 11, Theme.color(ThemeColor.EDITOR_TEXT_MUTED), false);
        input.requestCursor(graphics);
    }

    private int screenX(QuestView view) {
        return (int) screen.canvas.screenX(view.x() * QuestCanvas.GRID);
    }

    private int screenY(QuestView view) {
        return (int) screen.canvas.screenY(view.y() * QuestCanvas.GRID);
    }

    /** Half the on-screen size of a quest node. */
    private int halfSize(QuestView view) {
        return (int) (QuestCanvas.nodeSize(view) * screen.canvas.zoom() / 2);
    }

    private void errorBadges(GuiGraphicsExtractor graphics, List<QuestView> views) {
        Set<String> errored = screen.problems.erroredIds();
        for (QuestView view : views) {
            if (errored.contains(view.id().toString())) {
                int half = halfSize(view);
                graphics.blitSprite(GuiPipeline.TEXTURED, Theme.sprite(ThemeSprite.BADGE_ALERT), screenX(view) + half - 6, screenY(view) - half - 2, 8, 8);
            }
        }
    }

    /** A double outline in each other editor's colour around the quests they have selected, with their name. */
    private void otherSelections(GuiGraphicsExtractor graphics, List<QuestView> views) {
        for (ClientboundEditorPacket.Editor other : screen.others.list()) {
            for (Identifier selected : other.selection()) {
                for (QuestView view : views) {
                    if (view.id().equals(selected)) {
                        outline(graphics, view, other);
                    }
                }
            }
        }
    }

    private void outline(GuiGraphicsExtractor graphics, QuestView view, ClientboundEditorPacket.Editor other) {
        int sx = screenX(view);
        int sy = screenY(view);
        int half = halfSize(view) + 3;
        graphics.outline(sx - half, sy - half, half * 2, half * 2, other.color());
        graphics.outline(sx - half - 1, sy - half - 1, half * 2 + 2, half * 2 + 2, other.color());
        graphics.text(font, other.name(), sx - half, sy - half - 10, other.color(), true);
    }

    /** The names of the other editors in their colours, along the top of the canvas. */
    private void otherEditorsLegend(GuiGraphicsExtractor graphics) {
        QuestCanvas canvas = screen.canvas;
        int x = canvas.x0 + 6;
        for (ClientboundEditorPacket.Editor other : screen.others.list()) {
            graphics.fill(x, canvas.y0 + 7, x + 6, canvas.y0 + 13, other.color());
            graphics.text(font, other.name(), x + 9, canvas.y0 + 6, other.color(), true);
            x += font.width(other.name()) + 18;
        }
    }
}
