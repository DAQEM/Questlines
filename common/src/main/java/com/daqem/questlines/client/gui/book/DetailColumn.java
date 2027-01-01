package com.daqem.questlines.client.gui.book;

import com.daqem.questlines.client.gui.Theme;
import com.daqem.questlines.client.gui.theme.ThemeColor;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Consumer;

/**
 * Drawing pieces shared by the sections of the quest detail panel: section headings, rules, wrapped text and item
 * slots. Each method draws at {@code y} and returns the y below what it drew.
 */
final class DetailColumn {

    /** Side of an item slot in an objective, reward or unlock row. */
    static final int ICON = 18;

    private final BookUi ui;
    private final Consumer<ItemStack> onHoverStack;

    /** @param onHoverStack receives the item of a slot under the cursor, for the screen to show its tooltip */
    DetailColumn(BookUi ui, Consumer<ItemStack> onHoverStack) {
        this.ui = ui;
        this.onHoverStack = onHoverStack;
    }

    /** A bold section heading followed by a rule to the right edge. */
    int header(GuiGraphicsExtractor graphics, Component text, int left, int y, int width) {
        y += 3;
        Component bold = text.copy().withStyle(ChatFormatting.BOLD);
        ui.text(graphics, bold.getVisualOrderText(), left, y, Theme.color(ThemeColor.TEXT_DARK));
        int textWidth = ui.width(bold);
        int lineY = y + Math.round(4 * ui.textScale());
        graphics.fill(left + textWidth + 4, lineY, left + width, lineY + 1, Theme.color(ThemeColor.PAPER_LINE));
        return y + ui.lineHeight() + 3;
    }

    int separator(GuiGraphicsExtractor graphics, int left, int y, int width) {
        graphics.fill(left, y + 1, left + width, y + 2, Theme.color(ThemeColor.PAPER_LINE));
        return y + 6;
    }

    /** Text wrapped to {@code width}, one line under the other. */
    int lines(GuiGraphicsExtractor graphics, FormattedText text, int x, int y, int width, int color) {
        for (FormattedCharSequence line : ui.split(text, width)) {
            ui.text(graphics, line, x, y, color);
            y += ui.lineHeight();
        }
        return y;
    }

    /** Wrapped paragraphs; a blank paragraph leaves a 5 pixel gap. */
    int paragraphs(GuiGraphicsExtractor graphics, List<Component> paragraphs, int x, int y, int width, int color) {
        for (Component paragraph : paragraphs) {
            y = paragraph.getString().isBlank() ? y + 5 : lines(graphics, paragraph, x, y, width, color);
        }
        return y;
    }

    /**
     * An item slot with its icon and optional count; an empty icon shows a small placeholder square. Returns whether the
     * cursor is over the item, which is then reported as hovered.
     */
    boolean iconSlot(GuiGraphicsExtractor graphics, ItemStack icon, int x, int y, @Nullable String count) {
        graphics.fill(x, y, x + ICON, y + ICON, Theme.color(ThemeColor.PAPER_LINE));
        graphics.fill(x + 1, y + 1, x + ICON - 1, y + ICON - 1, Theme.color(ThemeColor.SLOT));
        if (icon.isEmpty()) {
            graphics.fill(x + 7, y + 7, x + 11, y + 11, Theme.color(ThemeColor.PAPER_EDGE));
            return false;
        }
        graphics.fakeItem(icon, x + 1, y + 1);
        if (count != null) {
            graphics.itemDecorations(ui.font, icon, x + 1, y + 1, count);
        }
        if (ui.hovered(x, y, x + ICON, y + ICON)) {
            onHoverStack.accept(icon);
            return true;
        }
        return false;
    }
}
