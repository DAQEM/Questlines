package com.daqem.questlines.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Small drawing helpers shared by the quest book, the tracker HUD and the toasts.
 */
public final class GuiUtil {

    private static final Map<ItemStackTemplate, ItemStack> ICONS = new HashMap<>();

    private GuiUtil() {
    }

    /** The item stack for an icon template, cached so screens do not build stacks every frame. */
    public static ItemStack icon(Optional<ItemStackTemplate> template) {
        return template.map(GuiUtil::icon).orElse(ItemStack.EMPTY);
    }

    public static ItemStack icon(ItemStackTemplate template) {
        if (ICONS.size() > 1024) {
            ICONS.clear();
        }
        return ICONS.computeIfAbsent(template, ItemStackTemplate::create);
    }

    public static void clearIconCache() {
        ICONS.clear();
    }

    /** How long each icon of a tag or multi-target objective is shown, like recipe viewers do. */
    public static final long CYCLE_MILLIS = 1000L;
    private static long cycleClock;
    private static long lastCycleUpdate;

    /**
     * The icon to show now for an objective that cycles through {@code icons}, or {@code fallback} when there is
     * nothing to cycle. Holding Shift pauses the cycle so a player can click the item they want.
     */
    public static ItemStack cycling(List<ItemStackTemplate> icons, Optional<ItemStackTemplate> fallback) {
        if (icons.size() <= 1) {
            return icons.isEmpty() ? icon(fallback) : icon(icons.getFirst());
        }
        return icon(icons.get(cycleIndex(icons.size(), cycleTime())));
    }

    /** Index of the icon shown at {@code time} milliseconds into the cycle. */
    public static int cycleIndex(int size, long time) {
        return size <= 0 ? 0 : (int) Math.floorMod(time / CYCLE_MILLIS, (long) size);
    }

    private static long cycleTime() {
        long now = Util.getMillis();
        if (lastCycleUpdate != 0 && !Minecraft.getInstance().hasShiftDown()) {
            cycleClock += now - lastCycleUpdate;
        }
        lastCycleUpdate = now;
        return cycleClock;
    }

    /** Draws an item centered on {@code (cx, cy)}, scaled by {@code scale} (1 = 16 px). */
    public static void item(GuiGraphicsExtractor graphics, ItemStack stack, float cx, float cy, float scale) {
        if (stack.isEmpty()) {
            return;
        }
        graphics.pose().pushMatrix();
        graphics.pose().translate(cx, cy);
        graphics.pose().scale(scale, scale);
        graphics.fakeItem(stack, -8, -8);
        graphics.pose().popMatrix();
    }

    /** A straight line of the given thickness, drawn as a rotated rectangle. */
    public static void line(GuiGraphicsExtractor graphics, float x1, float y1, float x2, float y2, int thickness, int color) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        int length = Math.round((float) Math.sqrt(dx * dx + dy * dy));
        if (length <= 0) {
            return;
        }
        int half = thickness / 2;
        graphics.pose().pushMatrix();
        graphics.pose().translate(x1, y1);
        graphics.pose().rotate((float) Math.atan2(dy, dx));
        graphics.fill(0, -half, length, thickness - half, color);
        graphics.pose().popMatrix();
    }

    /** An arrow head whose tip is at {@code (x2, y2)}, pointing away from {@code (x1, y1)}. */
    public static void arrowHead(GuiGraphicsExtractor graphics, float x1, float y1, float x2, float y2, int size, int color) {
        graphics.pose().pushMatrix();
        graphics.pose().translate(x2, y2);
        graphics.pose().rotate((float) Math.atan2(y2 - y1, x2 - x1));
        for (int i = 0; i < size; i++) {
            int half = size - i;
            graphics.fill(-size * 2 + i * 2, -half, -size * 2 + i * 2 + 2, half, color);
        }
        graphics.pose().popMatrix();
    }

    public static void progressBar(GuiGraphicsExtractor graphics, int x, int y, int width, int height, float fraction, int background, int fill) {
        graphics.fill(x, y, x + width, y + height, background);
        int filled = Math.round(width * Math.clamp(fraction, 0.0F, 1.0F));
        if (filled > 0) {
            graphics.fill(x, y, x + filled, y + height, fill);
            if (height > 2) {
                graphics.fill(x, y, x + filled, y + 1, lighten(fill, 0.25F));
            }
        }
    }

    /** A small rounded pill with centered text, used for badges and state chips. */
    public static int pill(GuiGraphicsExtractor graphics, Font font, String text, int x, int y, int color, int textColor) {
        int width = font.width(text) + 6;
        graphics.fill(x + 1, y, x + width - 1, y + 10, color);
        graphics.fill(x, y + 1, x + width, y + 9, color);
        graphics.text(font, text, x + 3, y + 1, textColor, false);
        return width;
    }

    /** Text cut to {@code maxWidth} with an ellipsis when it does not fit. */
    public static FormattedCharSequence ellipsize(Font font, FormattedText text, int maxWidth) {
        if (font.width(text) <= maxWidth) {
            return Language.getInstance().getVisualOrder(text);
        }
        int ellipsis = font.width("...");
        FormattedText cut = font.substrByWidth(text, Math.max(0, maxWidth - ellipsis));
        return Language.getInstance().getVisualOrder(FormattedText.composite(cut, FormattedText.of("...")));
    }

    public static int lighten(int color, float amount) {
        int a = color >>> 24;
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;
        r = (int) (r + (255 - r) * amount);
        g = (int) (g + (255 - g) * amount);
        b = (int) (b + (255 - b) * amount);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    public static int withAlpha(int color, float alpha) {
        return ((int) (Math.clamp(alpha, 0.0F, 1.0F) * 255) << 24) | (color & 0xFFFFFF);
    }

    public static boolean inside(double x, double y, int x0, int y0, int x1, int y1) {
        return x >= x0 && x < x1 && y >= y0 && y < y1;
    }
}
