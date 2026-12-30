package com.daqem.questlines.client.gui.editor;

import com.daqem.questlines.client.gui.GuiUtil;
import com.daqem.questlines.client.gui.Theme;
import com.daqem.questlines.client.gui.book.BookUi;
import com.daqem.questlines.client.gui.theme.ThemeColor;
import com.daqem.questlines.client.gui.theme.ThemeSprite;
import com.daqem.questlines.editor.DraftOps;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.List;

/**
 * The editor's left column: a scrolling list of the draft's questlines with their quest counts, and buttons for find
 * and replace, templates and a new questline below it.
 */
final class EditorSidebar {

    static final int WIDTH = 112;
    private static final int ENTRY = 18;
    /** Room below the list for the two button rows. */
    private static final int FOOTER = 36;

    private final EditorScreen screen;
    private final EditorActions actions;
    private final Font font = Minecraft.getInstance().font;
    private int scroll;

    EditorSidebar(EditorScreen screen, EditorActions actions) {
        this.screen = screen;
        this.actions = actions;
    }

    private int top() {
        return EditorToolbar.HEIGHT + 2;
    }

    private int bottom() {
        return screen.height - 4;
    }

    /** Scrolls the list when the mouse is over the sidebar; returns whether it did. */
    boolean scroll(double x, double y, double amount) {
        if (!GuiUtil.inside(x, y, 4, top(), WIDTH, bottom())) {
            return false;
        }
        scroll -= (int) (amount * ENTRY);
        return true;
    }

    void render(GuiGraphicsExtractor graphics) {
        int x0 = 4;
        int y0 = top();
        int x1 = WIDTH;
        int y1 = bottom();
        graphics.blitSprite(GuiPipeline.TEXTURED, Theme.sprite(ThemeSprite.INSET), x0, y0, x1 - x0, y1 - y0);
        List<Identifier> lines = DraftOps.questlines(screen.history.files);
        renderList(graphics, lines, x0, y0, x1, y1);
        renderButtons(graphics, x0, x1, y1);
        int max = Math.max(0, lines.size() * ENTRY - (y1 - y0 - 44));
        scroll = Math.clamp(scroll, 0, max);
    }

    private void renderList(GuiGraphicsExtractor graphics, List<Identifier> lines, int x0, int y0, int x1, int y1) {
        BookUi ui = screen.ui;
        ui.clip(x0, y0 + 2, x1, y1 - FOOTER);
        graphics.enableScissor(x0 + 2, y0 + 2, x1 - 2, y1 - FOOTER);
        int y = y0 + 4 - scroll;
        for (Identifier line : lines) {
            int count = DraftOps.questsIn(screen.history.files, line).size();
            boolean selected = line.equals(screen.navigation.questline());
            boolean hovered = ui.clickable(graphics, x0 + 3, y, x1 - 3, y + 16, () -> screen.navigation.showQuestline(line));
            graphics.blitSprite(GuiPipeline.TEXTURED, selected ? Theme.sprite(ThemeSprite.ENTRY_SELECTED) : hovered ? Theme.sprite(ThemeSprite.ENTRY_HOVERED) : Theme.sprite(ThemeSprite.ENTRY),
                    x0 + 3, y, x1 - x0 - 6, 16);
            String label = line.getPath() + " (" + count + ")";
            graphics.text(font, font.plainSubstrByWidth(label, x1 - x0 - 12), x0 + 6, y + 4, Theme.color(ThemeColor.TEXT_DARK), false);
            y += ENTRY;
        }
        graphics.disableScissor();
        ui.unclip();
    }

    private void renderButtons(GuiGraphicsExtractor graphics, int x0, int x1, int y1) {
        BookUi ui = screen.ui;
        ui.button(graphics, x0 + 3, y1 - 18, x1 - x0 - 6, 14, Component.translatable("questlines.editor.new_questline_button"),
                BookUi.Style.SLATE, true, actions::newQuestline);
        int half = (x1 - x0 - 7) / 2;
        ui.button(graphics, x0 + 3, y1 - 34, half, 14, Component.translatable("questlines.editor.find_button"),
                BookUi.Style.SLATE, true, () -> FindReplaceDialog.open(screen));
        ui.button(graphics, x0 + 4 + half, y1 - 34, half, 14, Component.translatable("questlines.editor.templates_button"),
                BookUi.Style.SLATE, true, actions::openTemplatesAtCenter);
    }
}
