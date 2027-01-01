package com.daqem.questlines.client.gui.editor;

import com.daqem.questlines.client.gui.GuiUtil;
import com.daqem.questlines.client.gui.Theme;
import com.daqem.questlines.client.gui.book.Scrollbar;
import com.daqem.questlines.client.gui.theme.ThemeColor;
import com.daqem.uilib.gui.widget.ButtonWidget;
import com.daqem.uilib.gui.widget.MultiLineEditBoxWidget;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * The inspector panel's rows: headings, notes, labelled fields and rows of controls stacked top to bottom, scrolled
 * inside the panel. Positions the rows' widgets, hides those scrolled out of view and draws labels, painted rows,
 * the highlight outline and the scroll bar.
 */
final class InspectorRows {

    private static final GsonBuilder PRETTY = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping();

    /** Height of a labelled field row. */
    static final int ROW = 30;
    /** Height of a button or edit box. */
    static final int CONTROL = 16;

    @FunctionalInterface
    interface Painter {
        void paint(GuiGraphicsExtractor graphics, int x, int y, int width);
    }

    private record Row(int offset, int height, Component label, boolean modified, List<AbstractWidget> widgets, @Nullable Painter painter,
                       @Nullable String key) {
    }

    private final Font font = Minecraft.getInstance().font;
    private final List<Row> rows = new ArrayList<>();
    private final List<Integer> positions = new ArrayList<>();
    private int x0;
    private int y0;
    private int width;
    private int height;
    private int contentHeight;
    private int scroll;

    /** Starts a new set of rows in the given panel bounds. */
    void reset(int x0, int y0, int width, int height) {
        this.x0 = x0;
        this.y0 = y0;
        this.width = width;
        this.height = height;
        rows.clear();
    }

    int x0() {
        return x0;
    }

    /** Width available to a row's controls. */
    int controlWidth() {
        return width - 8;
    }

    /** Height available to a tall control such as a JSON box. */
    int height() {
        return height;
    }

    boolean contains(double x, double y) {
        return GuiUtil.inside(x, y, x0, y0, x0 + width, y0 + height);
    }

    /** Whether a widget lies fully inside the panel's visible area. */
    boolean shows(AbstractWidget widget) {
        return widget.isVisible() && widget.getY() >= y0 && widget.getY() + widget.getHeight() <= y0 + height;
    }

    private int maxScroll() {
        return Math.max(0, contentHeight - (height - 4));
    }

    boolean scroll(double amount) {
        int max = maxScroll();
        int previous = scroll;
        scroll = Math.clamp(scroll - (int) (amount * 20), 0, max);
        layout();
        return previous != scroll || max > 0;
    }

    void scrollToTop() {
        scroll = 0;
    }

    // ------------------------------------------------------------------ rows

    static ButtonWidget button(Component label, int width, Runnable action) {
        return new ButtonWidget(0, 0, width, CONTROL, label, b -> action.run());
    }

    private void add(int rowHeight, Component label, boolean modified, List<AbstractWidget> widgets, @Nullable Painter painter,
                     @Nullable String key) {
        int offset = rows.isEmpty() ? 2 : rows.getLast().offset + rows.getLast().height;
        rows.add(new Row(offset, rowHeight, label, modified, widgets, painter, key));
    }

    void heading(Component text) {
        add(14, text, false, List.of(), null, null);
    }

    /** Wrapped dim text. */
    void note(Component text) {
        List<FormattedCharSequence> lines = font.split(text, width - 8);
        painted(lines.size() * 10 + 2, (g, x, y, w) -> {
            int ly = y;
            for (var line : lines) {
                g.text(font, line, x + 4, ly, Theme.color(ThemeColor.EDITOR_TEXT_DIM), false);
                ly += 10;
            }
        });
    }

    void painted(int rowHeight, Painter painter) {
        add(rowHeight, Component.empty(), false, List.of(), painter, null);
    }

    /** An unlabelled row of widgets side by side. */
    void controls(int rowHeight, List<AbstractWidget> widgets) {
        add(rowHeight, Component.empty(), false, widgets, null, null);
    }

    /** A single full-height control, such as a button across the panel. */
    void control(AbstractWidget widget) {
        controls(CONTROL + 4, List.of(widget));
    }

    /** A labelled field; {@code key} lets {@link InspectorView#focus} find and outline it. */
    void field(Component label, boolean modified, List<AbstractWidget> widgets, String key) {
        add(ROW, label, modified, widgets, null, key);
    }

    /** A list entry: its summary (which opens or closes it), move up, move down and remove. */
    void listRow(String summary, boolean open, Runnable toggle, IntConsumer move, Runnable remove) {
        List<AbstractWidget> widgets = new ArrayList<>();
        ButtonWidget select = button(Component.literal(summary), width - 8 - 3 * 15, toggle);
        select.active = !open;
        widgets.add(select);
        widgets.add(button(Component.literal("▲"), 14, () -> move.accept(-1)));
        widgets.add(button(Component.literal("▼"), 14, () -> move.accept(1)));
        widgets.add(button(Component.literal("✕"), 14, remove));
        controls(CONTROL + 2, widgets);
    }

    /**
     * A box to edit {@code value} as raw JSON, {@code margin} pixels shorter than the panel, and an Apply button that
     * hands the text to {@code apply}. When {@code apply} throws, for example on a syntax error, {@code status} gets
     * the invalid JSON message.
     */
    void jsonEditor(@Nullable JsonElement value, int margin, Consumer<String> apply, Consumer<Component> status) {
        MultiLineEditBoxWidget box = new MultiLineEditBoxWidget(font, 0, 0, controlWidth(), Math.max(80, height() - margin),
                Component.empty(), Component.translatable("questlines.editor.tab.json"));
        box.setCharacterLimit(EditorLimits.DOCUMENT);
        box.setValue(value == null ? "" : PRETTY.create().toJson(value), true);
        controls(box.getHeight() + 4, List.of(box));
        control(button(Component.translatable("questlines.editor.apply"), controlWidth(), () -> {
            try {
                apply.accept(box.getValue());
            } catch (RuntimeException e) {
                status.accept(Component.translatable("questlines.editor.invalid_json", String.valueOf(e.getMessage())).withStyle(ChatFormatting.RED));
            }
        }));
    }

    /** Entry {@code index} of a list of typed objects; an entry that is not an object reads as an empty one. */
    static JsonObject entry(JsonArray list, int index) {
        JsonElement element = list.get(index);
        return element.isJsonObject() ? element.getAsJsonObject() : new JsonObject();
    }

    /** The {@code type} of a typed object, or {@code ?} when it has none. */
    static String typeOf(JsonObject item) {
        return item.has("type") ? item.get("type").getAsString() : "?";
    }

    /** The label of list entry {@code index}: its number, {@code marker}, its type and its {@link #summary}. */
    static String entryLabel(int index, String marker, JsonObject item) {
        return (index + 1) + ". " + marker + typeOf(item) + summary(item);
    }

    /** The first identifying value of a list entry, such as its item or title, for its summary. */
    static String summary(JsonObject item) {
        for (String key : List.of("title", "item", "block", "entity", "items", "blocks", "entities", "quest", "command", "table", "effect")) {
            JsonElement value = item.get(key);
            if (value != null && value.isJsonPrimitive()) {
                return ": " + value.getAsString();
            }
        }
        return "";
    }

    /** Ends building: adds the widgets to the screen and scrolls to {@code scrollTo}'s row if there is one. */
    void finish(Consumer<AbstractWidget> addWidget, @Nullable String scrollTo) {
        contentHeight = rows.isEmpty() ? 0 : rows.getLast().offset + rows.getLast().height;
        scroll = Math.clamp(scroll, 0, maxScroll());
        for (Row row : rows) {
            row.widgets.forEach(addWidget);
        }
        if (scrollTo != null) {
            for (Row row : rows) {
                if (scrollTo.equals(row.key)) {
                    scroll = Math.clamp(row.offset - 20, 0, maxScroll());
                    break;
                }
            }
        }
        layout();
    }

    // ------------------------------------------------------------------ layout and render

    private void layout() {
        positions.clear();
        for (Row row : rows) {
            int y = y0 + row.offset - scroll;
            boolean labelled = !row.label.getString().isEmpty() && !row.widgets.isEmpty();
            int wy = y + (labelled ? 11 : 1);
            boolean visible = y >= y0 && y + row.height <= y0 + height;
            int x = x0 + 4;
            for (AbstractWidget widget : row.widgets) {
                widget.setPosition(x, wy);
                widget.setVisible(visible || (wy >= y0 && wy + widget.getHeight() <= y0 + height));
                x += widget.getWidth() + 1;
            }
            positions.add(y);
        }
    }

    void render(GuiGraphicsExtractor graphics, InspectorView view) {
        graphics.enableScissor(x0, y0, x0 + width, y0 + height);
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            int y = positions.get(i);
            if (y + row.height >= y0 && y <= y0 + height) {
                renderRow(graphics, row, y, view);
            }
        }
        graphics.disableScissor();
        Scrollbar.render(graphics, Scrollbar.EDITOR, x0 + width - 3, y0 + 2, y0 + height - 2, contentHeight, scroll);
    }

    private void renderRow(GuiGraphicsExtractor graphics, Row row, int y, InspectorView view) {
        if (!row.label.getString().isEmpty()) {
            boolean headingRow = row.widgets.isEmpty() && row.painter == null;
            int color = headingRow ? Theme.color(ThemeColor.EDITOR_ACCENT) : row.modified ? Theme.color(ThemeColor.EDITOR_TEXT) : Theme.color(ThemeColor.EDITOR_TEXT_DIM);
            graphics.text(font, GuiUtil.ellipsize(font, row.label, width - 8), x0 + 4, y + 2, color, headingRow);
            if (row.modified) {
                graphics.fill(x0 + 1, y + 2, x0 + 3, y + 9, Theme.color(ThemeColor.EDITOR_ACCENT));
            }
        }
        if (row.painter != null) {
            row.painter.paint(graphics, x0, y, width);
        }
        if (view.highlighted(row.key)) {
            graphics.outline(x0 + 1, y, width - 2, row.height, Theme.color(ThemeColor.EDITOR_ACCENT));
        }
    }
}
