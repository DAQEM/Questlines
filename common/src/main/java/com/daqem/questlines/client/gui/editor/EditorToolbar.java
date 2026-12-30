package com.daqem.questlines.client.gui.editor;

import com.daqem.questlines.client.BookKeys;
import com.daqem.questlines.client.gui.GuiUtil;
import com.daqem.questlines.client.gui.Theme;
import com.daqem.questlines.client.gui.book.BookUi;
import com.daqem.questlines.client.gui.packmaker.PackmakerClient;
import com.daqem.questlines.client.gui.theme.ThemeColor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;

/**
 * The editor's top bar: the title and questline id, a status line for recent messages, and the buttons for publish,
 * discard, close, problems, conflicts, stats, bulk generation, undo and redo, laid out from the right edge.
 */
final class EditorToolbar {

    static final int HEIGHT = 24;
    private static final int BUTTON_Y = 5;
    private static final int BUTTON_HEIGHT = 14;
    private static final int TEXT_Y = 8;
    private static final long STATUS_MILLIS = 6000;

    private final EditorScreen screen;
    private final EditorActions actions;
    private final Font font = Minecraft.getInstance().font;
    private Component status = Component.empty();
    private long statusTime;

    EditorToolbar(EditorScreen screen, EditorActions actions) {
        this.screen = screen;
        this.actions = actions;
    }

    /** Shows a message in the status line for a few seconds. */
    void setStatus(Component message) {
        status = message;
        statusTime = Util.getMillis();
    }

    void render(GuiGraphicsExtractor graphics) {
        graphics.fill(0, 0, screen.width, HEIGHT, Theme.color(ThemeColor.EDITOR_BAR));
        Component title = Component.translatable("questlines.editor.title");
        graphics.text(font, title, 6, TEXT_Y, Theme.color(ThemeColor.EDITOR_ACCENT), true);
        int right = sessionButtons(graphics, screen.edge() - 4);
        right = problemsButton(graphics, right);
        right = conflictsButton(graphics, right);
        right = statsButton(graphics, right);
        right = bulkButton(graphics, right);
        right = historyButtons(graphics, right);
        // Drawn after the buttons so a long questline id is shortened to the space they leave.
        lineAndStatus(graphics, 10 + font.width(title), right);
    }

    /** Publish, discard and close; returns the left edge of the leftmost. */
    private int sessionButtons(GuiGraphicsExtractor graphics, int right) {
        BookUi ui = screen.ui;
        right -= 52;
        ui.button(graphics, right, BUTTON_Y, 50, BUTTON_HEIGHT, Component.translatable("questlines.editor.publish"), BookUi.Style.GOLD, true, actions::publish);
        right -= 52;
        ui.button(graphics, right, BUTTON_Y, 50, BUTTON_HEIGHT, Component.translatable("questlines.editor.discard"), BookUi.Style.SLATE, true, actions::discard);
        right -= 52;
        ui.button(graphics, right, BUTTON_Y, 50, BUTTON_HEIGHT, Component.translatable("questlines.editor.close"), BookUi.Style.SLATE, true, screen::onClose);
        return right;
    }

    /** The problems toggle, marked when there are errors. */
    private int problemsButton(GuiGraphicsExtractor graphics, int right) {
        EditorProblems problems = screen.problems;
        long errors = problems.errors();
        Component label = Component.translatable("questlines.editor.problems", problems.size());
        int width = Math.max(64, font.width(label) + 10);
        right -= width + 2;
        boolean hovered = screen.ui.button(graphics, right, BUTTON_Y, width, BUTTON_HEIGHT, label, BookUi.Style.SLATE, true, problems::toggle);
        if (errors > 0) {
            errorMark(graphics, right);
        }
        if (hovered && !problems.isEmpty()) {
            tooltip(graphics, Component.translatable("questlines.editor.problems.tooltip", errors, problems.size() - errors));
        }
        return right;
    }

    /** Opens the conflicts dialog; only shown while there are conflicts. */
    private int conflictsButton(GuiGraphicsExtractor graphics, int right) {
        if (screen.conflicts().isEmpty()) {
            return right;
        }
        Component label = Component.translatable("questlines.editor.conflicts", screen.conflicts().size());
        int width = font.width(label) + 10;
        right -= width + 2;
        screen.ui.button(graphics, right, BUTTON_Y, width, BUTTON_HEIGHT, label, BookUi.Style.GOLD, true, () -> EditorDialogs.conflicts(screen));
        errorMark(graphics, right);
        return right;
    }

    private int statsButton(GuiGraphicsExtractor graphics, int right) {
        Component label = Component.translatable("questlines.editor.stats");
        int width = font.width(label) + 10;
        right -= width + 2;
        BookUi.Style style = PackmakerClient.statsShown() ? BookUi.Style.GOLD : BookUi.Style.SLATE;
        if (screen.ui.button(graphics, right, BUTTON_Y, width, BUTTON_HEIGHT, label, style, true, actions::toggleStats)) {
            tooltip(graphics, Component.translatable("questlines.editor.stats.tooltip", BookKeys.EDITOR_STATS.label()));
        }
        return right;
    }

    private int bulkButton(GuiGraphicsExtractor graphics, int right) {
        Component label = Component.translatable("questlines.editor.bulk");
        int width = font.width(label) + 10;
        right -= width + 2;
        if (screen.ui.button(graphics, right, BUTTON_Y, width, BUTTON_HEIGHT, label, BookUi.Style.SLATE, true, screen::openBulkGenerate)) {
            tooltip(graphics, Component.translatable("questlines.editor.bulk.tooltip", BookKeys.EDITOR_GENERATE.label()));
        }
        return right;
    }

    /** Redo, then undo to its left, each with the step it would take as tooltip. */
    private int historyButtons(GuiGraphicsExtractor graphics, int right) {
        DraftHistory history = screen.history;
        right -= 18;
        boolean redo = history.canRedo();
        if (screen.ui.button(graphics, right, BUTTON_Y, 16, BUTTON_HEIGHT, Component.literal("↷"), BookUi.Style.SLATE, redo, () -> screen.travel(true)) && redo) {
            tooltip(graphics, Component.translatable("questlines.editor.redo", Component.translatable(history.next())));
        }
        right -= 18;
        boolean undo = history.canUndo();
        if (screen.ui.button(graphics, right, BUTTON_Y, 16, BUTTON_HEIGHT, Component.literal("↶"), BookUi.Style.SLATE, undo, () -> screen.travel(false)) && undo) {
            tooltip(graphics, Component.translatable("questlines.editor.undo", Component.translatable(history.last())));
        }
        return right;
    }

    /** The questline id, then a recent status message or the validating hint, both fitted before {@code right}. */
    private void lineAndStatus(GuiGraphicsExtractor graphics, int x, int right) {
        Component lineText = screen.navigation.questline() == null ? Component.empty() : Component.literal(screen.navigation.questline().toString());
        FormattedCharSequence line = GuiUtil.ellipsize(font, lineText, Math.max(0, right - x - 4));
        graphics.text(font, line, x, TEXT_Y, Theme.color(ThemeColor.EDITOR_TEXT_DIM), false);
        int statusX = x + font.width(line) + 10;
        if (!status.getString().isEmpty() && Util.getMillis() - statusTime < STATUS_MILLIS) {
            graphics.text(font, GuiUtil.ellipsize(font, status, Math.max(10, right - x - font.width(line) - 16)),
                    statusX, TEXT_Y, Theme.color(ThemeColor.EDITOR_TEXT), false);
        } else if (screen.sync.validating()) {
            graphics.text(font, Component.translatable("questlines.editor.validating"), statusX, TEXT_Y, Theme.color(ThemeColor.EDITOR_TEXT_MUTED), false);
        }
    }

    private void errorMark(GuiGraphicsExtractor graphics, int x) {
        graphics.fill(x + 2, BUTTON_Y + 2, x + 5, BUTTON_Y + 12, Theme.color(ThemeColor.EDITOR_ERROR_MARK));
    }

    private void tooltip(GuiGraphicsExtractor graphics, Component text) {
        graphics.setTooltipForNextFrame(font, text, screen.ui.mouseX, screen.ui.mouseY);
    }
}
