package com.daqem.questlines.client.gui.book;

import com.daqem.questlines.client.BookKeys;
import com.daqem.questlines.client.data.ClientQuestData;
import com.daqem.questlines.client.gui.GuiUtil;
import com.daqem.questlines.client.gui.Theme;
import com.daqem.questlines.client.gui.theme.ThemeColor;
import com.daqem.questlines.network.view.QuestView;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * The search field at the top of the sidebar: its box with a clear button, the text field placed inside it at the
 * text scale, and the keys while it has focus. A query replaces the questline list with the matching quests and dims
 * the quests that do not match.
 */
final class BookSearch {

    private static final int HEIGHT = 16;

    private final BookUi ui;
    private final BookFrame frame;
    private final Consumer<@Nullable GuiEventListener> setFocused;
    private final Runnable onChange;
    private String query = "";
    private @Nullable ScaledEditBox box;
    /** Whether the box shows the short hint, because the long one does not fit at the text scale. */
    private boolean shortHint;

    /**
     * @param setFocused gives a widget the screen's focus, or takes it away with null
     * @param onChange   called when the query changes
     */
    BookSearch(BookUi ui, BookFrame frame, Consumer<@Nullable GuiEventListener> setFocused, Runnable onChange) {
        this.ui = ui;
        this.frame = frame;
        this.setFocused = setFocused;
        this.onChange = onChange;
    }

    String query() {
        return query;
    }

    /** The query as it is matched: trimmed and in lower case. */
    String normalizedQuery() {
        return query.trim().toLowerCase(Locale.ROOT);
    }

    /** The state chips and the query, which dim the quests that do not match. */
    QuestFilter filter() {
        return new QuestFilter(BookSession.FILTERS, query);
    }

    /** Every quest of the book that matches the query, in book order. */
    List<QuestView> matches(String normalizedQuery) {
        List<QuestView> matches = new ArrayList<>();
        for (QuestView quest : ClientQuestData.allQuests()) {
            if (QuestFilter.matchesQuery(quest, normalizedQuery)) {
                matches.add(quest);
            }
        }
        return matches;
    }

    @Nullable ScaledEditBox box() {
        return box;
    }

    /** Makes a new text field for the current layout, keeping the query; the screen adds it as a widget. */
    ScaledEditBox createBox() {
        int sx0 = frame.sideX0 + 3;
        int sy0 = frame.sideY0 + 3;
        int sx1 = frame.sideX1 - 3;
        int clearWidth = query.isEmpty() ? 0 : 12;
        ScaledEditBox box = new ScaledEditBox(ui.font, sx0 + 4, sy0 + 3, Math.max(10, sx1 - sx0 - 6 - clearWidth), 10,
                Component.translatable("questlines.screen.search"));
        this.box = box;
        box.setBordered(false);
        box.setMaxLength(48);
        box.setTextShadow(false);
        style();
        box.setValue(query);
        box.setResponder(value -> {
            query = value;
            onChange.run();
            place();
        });
        return box;
    }

    boolean isFocused() {
        return box != null && box.isFocused();
    }

    void focus() {
        if (box != null) {
            setFocused.accept(box);
            box.setCanChangeValue(true);
        }
    }

    void unfocus() {
        if (isFocused()) {
            setFocused.accept(null);
        }
    }

    /** Whether the point is on the search box, border included. */
    boolean contains(double x, double y) {
        int sx0 = frame.sideX0 + 3;
        int sy0 = frame.sideY0 + 3;
        return GuiUtil.inside(x, y, sx0, sy0, frame.sideX1 - 3, sy0 + height() - 2);
    }

    /**
     * Places the field inside its box for the text scale: at 1x 10 high, 3 below the box's top, 4 in from its left
     * and up to the clear button. Done every frame, since the text scale can change while the book is open.
     */
    void place() {
        if (box == null) {
            return;
        }
        float scale = ui.textScale();
        int sx0 = frame.sideX0 + 3;
        int sy0 = frame.sideY0 + 3;
        int sx1 = frame.sideX1 - 3;
        int width = Math.max(10, sx1 - sx0 - 6 - clearWidth());
        int glyphs = Math.round(8 * scale);
        box.place(sx0 + 4, sy0 + (height() - 2 - glyphs) / 2, width, Math.round(10 * scale), scale);
        boolean shortHint = scale != 1.0F && ui.font.width(hint(false)) > box.getWidth();
        if (shortHint != this.shortHint) {
            this.shortHint = shortHint;
            style();
        }
    }

    /** Height of the search box with its border: 16 at the normal text size. */
    int height() {
        return Math.max(HEIGHT, ui.fontHeight() + 7);
    }

    /** Width of the clear button at the right of the search box, 0 without search text: 12 at the normal text size. */
    private int clearWidth() {
        return query.isEmpty() ? 0 : Math.max(12, Math.round(12 * ui.textScale()));
    }

    private static Component hint(boolean shortHint) {
        return shortHint ? Component.translatable("questlines.screen.search")
                : Component.translatable("questlines.screen.search_hint", BookKeys.SEARCH.label());
    }

    /** Takes the text and hint colors of the current theme. */
    void style() {
        if (box != null) {
            box.setTextColor(Theme.color(ThemeColor.SEARCH_TEXT));
            box.setHint(hint(shortHint).copy().withColor(Theme.color(ThemeColor.SEARCH_HINT) & 0xFFFFFF));
        }
    }

    /** Draws the box around the field and, with search text, the clear button at its right. */
    void render(GuiGraphicsExtractor graphics) {
        int sx0 = frame.sideX0 + 3;
        int sy0 = frame.sideY0 + 3;
        int sx1 = frame.sideX1 - 3;
        int sy1 = sy0 + height() - 2;
        int borderColor = isFocused() ? Theme.color(ThemeColor.GOLD) : Theme.color(ThemeColor.SEARCH_BORDER);
        graphics.fill(sx0, sy0, sx1, sy1, borderColor);
        graphics.fill(sx0 + 1, sy0 + 1, sx1 - 1, sy1 - 1, Theme.color(ThemeColor.SEARCH_BACKGROUND));

        int clearWidth = clearWidth();
        if (ui.hovered(sx0, sy0, sx1 - clearWidth, sy1)) {
            graphics.requestCursor(CursorTypes.IBEAM);
        }
        if (!query.isEmpty()) {
            renderClearButton(graphics, sx1, sy0, sy1, clearWidth);
        }
    }

    private void renderClearButton(GuiGraphicsExtractor graphics, int sx1, int sy0, int sy1, int clearWidth) {
        boolean clearHover = ui.clickable(graphics, sx1 - clearWidth + 1, sy0 + 1, sx1 - 1, sy1 - 1, () -> {
            if (box != null) {
                box.setValue("");
            } else {
                query = "";
                onChange.run();
            }
        });
        int clearColor = clearHover ? Theme.color(ThemeColor.GOLD) : Theme.color(ThemeColor.SIDEBAR_MUTED);
        if (ui.textScale() == 1.0F) {
            graphics.centeredText(ui.font, "×", sx1 - 6, sy0 + 3, clearColor);
        } else {
            ui.centeredText(graphics, Component.literal("×").getVisualOrderText(), sx1 - clearWidth / 2,
                    sy0 + (height() - 2 - Math.round(8 * ui.textScale())) / 2, clearColor);
        }
    }

    /**
     * Keys while the field has focus, other than Tab: Escape clears the text, or leaves the field when it is empty;
     * Enter opens the first matching quest with {@code open} and leaves the field; other keys edit the text.
     */
    void keyPressed(KeyEvent event, Consumer<Identifier> open) {
        if (box == null) {
            return;
        }
        if (event.isEscape()) {
            if (!box.getValue().isEmpty()) {
                box.setValue("");
            } else {
                unfocus();
            }
            return;
        }
        if (event.isConfirmation()) {
            String normalized = normalizedQuery();
            if (!normalized.isEmpty()) {
                List<QuestView> matches = matches(normalized);
                if (!matches.isEmpty()) {
                    open.accept(matches.getFirst().id());
                }
            }
            unfocus();
            return;
        }
        box.keyPressed(event);
    }
}
