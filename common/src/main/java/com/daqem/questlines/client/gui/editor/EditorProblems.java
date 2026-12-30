package com.daqem.questlines.client.gui.editor;

import com.daqem.questlines.client.gui.Theme;
import com.daqem.questlines.client.gui.book.QuestCanvas;
import com.daqem.questlines.client.gui.theme.ThemeColor;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The validation problems of the draft as the server last reported them, and the panel listing them over the bottom of
 * the canvas. Clicking a problem jumps to the field it is about.
 */
final class EditorProblems {

    private static final int ROW = 11;
    private static final int MAX_ROWS = 8;

    private final EditorScreen screen;
    private final Font font = Minecraft.getInstance().font;
    private List<JsonObject> list = List.of();
    private boolean shown;
    private int scroll;

    EditorProblems(EditorScreen screen) {
        this.screen = screen;
    }

    void set(List<JsonObject> problems) {
        list = problems;
    }

    int size() {
        return list.size();
    }

    boolean isEmpty() {
        return list.isEmpty();
    }

    long errors() {
        return list.stream().filter(EditorProblems::error).count();
    }

    /** Ids of the quests with at least one error, for the canvas badges. */
    Set<String> erroredIds() {
        Set<String> errored = new HashSet<>();
        for (JsonObject problem : list) {
            if (error(problem)) {
                errored.add(problem.get("id").getAsString());
            }
        }
        return errored;
    }

    private static boolean error(JsonObject problem) {
        return problem.get("error").getAsBoolean();
    }

    void toggle() {
        shown = !shown;
    }

    /** Scrolls the open panel when the mouse is over it; returns whether it did. */
    boolean scroll(double x, double y, double amount) {
        QuestCanvas canvas = screen.canvas;
        if (shown && canvas.contains(x, y) && y > canvas.y1 - 110) {
            scroll -= (int) Math.signum(amount);
            return true;
        }
        return false;
    }

    void render(GuiGraphicsExtractor graphics) {
        if (!shown) {
            return;
        }
        QuestCanvas canvas = screen.canvas;
        int x0 = canvas.x0 + 4;
        int x1 = canvas.x1 - 4;
        int y1 = canvas.y1 - 14;
        int rows = Math.min(MAX_ROWS, Math.max(1, list.size()));
        int y0 = y1 - rows * ROW - 16;
        graphics.fill(x0, y0, x1, y1, Theme.color(ThemeColor.EDITOR_BAR, 0xE0));
        graphics.text(font, Component.translatable("questlines.editor.problems.title"), x0 + 4, y0 + 4, Theme.color(ThemeColor.EDITOR_ACCENT), false);
        if (list.isEmpty()) {
            graphics.text(font, Component.translatable("questlines.editor.problems.none"), x0 + 4, y0 + 16, Theme.color(ThemeColor.EDITOR_TEXT), false);
            return;
        }
        scroll = Math.clamp(scroll, 0, Math.max(0, list.size() - rows));
        for (int i = 0; i < rows && i + scroll < list.size(); i++) {
            renderRow(graphics, list.get(i + scroll), x0, x1, y0 + 16 + i * ROW);
        }
    }

    private void renderRow(GuiGraphicsExtractor graphics, JsonObject problem, int x0, int x1, int y) {
        Identifier id = Identifier.tryParse(problem.get("id").getAsString());
        boolean error = error(problem);
        Identifier document = problem.has("document") ? Identifier.tryParse(problem.get("document").getAsString()) : id;
        String field = problem.has("field") ? problem.get("field").getAsString() : null;
        boolean hovered = screen.ui.clickable(graphics, x0, y, x1, y + ROW, () -> screen.jumpTo(document, field));
        if (hovered && problem.has("file")) {
            graphics.setTooltipForNextFrame(font, Component.literal(location(problem)), screen.ui.mouseX, screen.ui.mouseY);
        }
        graphics.text(font, font.plainSubstrByWidth(text(problem, id, field), x1 - x0 - 14), x0 + 12, y + 1,
                hovered ? Theme.color(ThemeColor.EDITOR_ACCENT) : error ? Theme.color(ThemeColor.EDITOR_ERROR) : Theme.color(ThemeColor.EDITOR_WARNING), false);
        graphics.fill(x0 + 4, y + 2, x0 + 8, y + 8, error ? Theme.color(ThemeColor.EDITOR_ERROR_MARK) : Theme.color(ThemeColor.EDITOR_WARNING_MARK));
    }

    private static String text(JsonObject problem, @Nullable Identifier id, @Nullable String field) {
        return (id == null ? "?" : id.getPath()) + (field == null ? "" : " [" + field + "]") + ": "
                + problem.get("message").getAsString();
    }

    /** The file and line a problem was found at. */
    private static String location(JsonObject problem) {
        return problem.get("file").getAsString() + (problem.has("line") ? ":" + problem.get("line").getAsInt() : "");
    }
}
