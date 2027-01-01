package com.daqem.questlines.client.gui.book;

import com.daqem.questlines.client.config.QuestlinesClientConfig;
import com.daqem.questlines.client.gui.GuiUtil;
import com.daqem.questlines.client.gui.Theme;
import com.daqem.questlines.client.gui.theme.ThemeColor;
import com.daqem.questlines.client.gui.theme.ThemeMetric;
import com.daqem.questlines.client.gui.theme.ThemeSprite;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.progress.QuestState;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Immediate-mode helpers for the quest book: widgets are drawn every frame and register a click region while
 * drawing, which keeps scrolling panels and data refreshes simple. Every click region is also a stop of the keyboard
 * focus ring: Tab moves through them in drawing order, Enter activates the focused one, and its label is narrated.
 */
public final class BookUi {

    public enum Style {
        SLATE,
        GOLD
    }

    private record Hit(int x0, int y0, int x1, int y1, Runnable action, @Nullable Component label) {
    }

    final Minecraft minecraft = Minecraft.getInstance();
    public final Font font = minecraft.font;
    private final List<Hit> hits = new ArrayList<>();
    private final List<Hit> pending = new ArrayList<>();
    public int mouseX;
    public int mouseY;
    /** Clip rectangle {x0, y0, x1, y1} for hover tests and click regions, or null. */
    private int @Nullable [] clip;
    /** Index of the keyboard-focused click region, or -1 when the keyboard focus ring is not in use. */
    private int focusIndex = -1;
    /** Text size multiplier for quest text, read once per frame. */
    private float textScale = 1.0F;

    public void begin(int mouseX, int mouseY) {
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        this.pending.clear();
        this.clip = null;
        this.textScale = (float) Math.clamp(QuestlinesClientConfig.TEXT_SCALE.get(), 0.5, 2.0);
    }

    /** Makes the click regions registered this frame active. */
    public void end() {
        hits.clear();
        hits.addAll(pending);
        if (focusIndex >= hits.size()) {
            focusIndex = hits.isEmpty() ? -1 : hits.size() - 1;
        }
    }

    public void clip(int x0, int y0, int x1, int y1) {
        clip = new int[]{x0, y0, x1, y1};
    }

    public void unclip() {
        clip = null;
    }

    boolean hovered(int x0, int y0, int x1, int y1) {
        if (!GuiUtil.inside(mouseX, mouseY, x0, y0, x1, y1)) {
            return false;
        }
        return clip == null || GuiUtil.inside(mouseX, mouseY, clip[0], clip[1], clip[2], clip[3]);
    }

    /** Registers a click region; returns whether the mouse is over it. */
    public boolean clickable(GuiGraphicsExtractor graphics, int x0, int y0, int x1, int y1, Runnable action) {
        return clickable(graphics, x0, y0, x1, y1, null, action);
    }

    /**
     * Registers a click region with the text the narrator reads when the keyboard focus reaches it; returns whether the
     * mouse is over it (or the keyboard focus is on it).
     */
    public boolean clickable(GuiGraphicsExtractor graphics, int x0, int y0, int x1, int y1, @Nullable Component label, Runnable action) {
        int cx0 = x0, cy0 = y0, cx1 = x1, cy1 = y1;
        if (clip != null) {
            cx0 = Math.max(cx0, clip[0]);
            cy0 = Math.max(cy0, clip[1]);
            cx1 = Math.min(cx1, clip[2]);
            cy1 = Math.min(cy1, clip[3]);
        }
        if (cx0 >= cx1 || cy0 >= cy1) {
            return false;
        }
        boolean focused = pending.size() == focusIndex;
        pending.add(new Hit(cx0, cy0, cx1, cy1, action, label));
        if (focused) {
            focusOutline(graphics, cx0, cy0, cx1, cy1);
        }
        boolean hovered = hovered(x0, y0, x1, y1);
        if (hovered) {
            graphics.requestCursor(CursorTypes.POINTING_HAND);
        }
        return hovered || focused;
    }

    /** The keyboard focus outline, drawn just outside a region. */
    void focusOutline(GuiGraphicsExtractor graphics, int x0, int y0, int x1, int y1) {
        int w = Theme.metric(ThemeMetric.FOCUS_WIDTH);
        int color = Theme.color(ThemeColor.FOCUS);
        graphics.fill(x0 - w, y0 - w, x1 + w, y0, color);
        graphics.fill(x0 - w, y1, x1 + w, y1 + w, color);
        graphics.fill(x0 - w, y0, x0, y1, color);
        graphics.fill(x1, y0, x1 + w, y1, color);
    }

    /** Runs the topmost click region under the cursor. */
    public boolean click(double x, double y) {
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit hit = hits.get(i);
            if (GuiUtil.inside(x, y, hit.x0, hit.y0, hit.x1, hit.y1)) {
                // Actions that read the pointer (sliders) see where the click happened, not the last frame's position.
                mouseX = (int) x;
                mouseY = (int) y;
                playClick();
                hit.action.run();
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ keyboard focus ring

    /** Moves the keyboard focus to the next (or previous) control and returns what to narrate, or null when there are none. */
    @Nullable Component moveFocus(boolean forward) {
        if (hits.isEmpty()) {
            focusIndex = -1;
            return null;
        }
        if (focusIndex < 0) {
            focusIndex = forward ? 0 : hits.size() - 1;
        } else {
            focusIndex = Math.floorMod(focusIndex + (forward ? 1 : -1), hits.size());
        }
        return focusedLabel();
    }

    boolean hasFocus() {
        return focusIndex >= 0 && focusIndex < hits.size();
    }

    void clearFocus() {
        focusIndex = -1;
    }

    /** Index of the focused control in drawing order, -1 without focus; for tests. */
    int focusIndex() {
        return focusIndex;
    }

    @Nullable Component focusedLabel() {
        if (!hasFocus()) {
            return null;
        }
        Component label = hits.get(focusIndex).label();
        return label != null ? label : Component.translatable("questlines.narration.control", focusIndex + 1, hits.size());
    }

    /** Runs the focused control; returns false without focus. */
    boolean activateFocused() {
        if (!hasFocus()) {
            return false;
        }
        playClick();
        hits.get(focusIndex).action().run();
        return true;
    }

    void playClick() {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK));
    }

    // ------------------------------------------------------------------ scaled quest text

    /** The text size setting, independent of the GUI scale. */
    public float textScale() {
        return textScale;
    }

    /** Height of one line of quest text. */
    int lineHeight() {
        return Math.round(10 * textScale);
    }

    /** Splits quest text into lines of at most {@code width} GUI pixels at the text scale. */
    List<FormattedCharSequence> split(FormattedText text, int width) {
        return font.split(text, Math.max(1, (int) (width / textScale)));
    }

    /** Width of {@code text} at the text scale. */
    int width(FormattedText text) {
        return Math.round(font.width(text) * textScale);
    }

    int width(String text) {
        return Math.round(font.width(text) * textScale);
    }

    /** Draws one line of quest text at the text scale. */
    public void text(GuiGraphicsExtractor graphics, FormattedCharSequence line, int x, int y, int color) {
        if (textScale == 1.0F) {
            graphics.text(font, line, x, y, color, false);
            return;
        }
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.pose().scale(textScale, textScale);
        graphics.text(font, line, 0, 0, color, false);
        graphics.pose().popMatrix();
    }

    public void text(GuiGraphicsExtractor graphics, String text, int x, int y, int color) {
        text(graphics, Component.literal(text).getVisualOrderText(), x, y, color);
    }

    /** One line of quest text cut to {@code width} with an ellipsis. */
    FormattedCharSequence ellipsize(FormattedText text, int width) {
        return GuiUtil.ellipsize(font, text, Math.max(1, (int) (width / textScale)));
    }

    /** Height of the glyphs of one line at the text scale: 9 at 1x. */
    int fontHeight() {
        return Math.round(font.lineHeight * textScale);
    }

    /** Whether text is drawn larger than normal, so labels may take a second line instead of being cut short. */
    boolean enlarged() {
        return textScale > 1.0F;
    }

    /** Draws one line at the text scale, with or without the font shadow. */
    public void text(GuiGraphicsExtractor graphics, FormattedCharSequence line, int x, int y, int color, boolean shadow) {
        if (textScale == 1.0F) {
            graphics.text(font, line, x, y, color, shadow);
            return;
        }
        graphics.pose().pushMatrix();
        graphics.pose().translate(x, y);
        graphics.pose().scale(textScale, textScale);
        graphics.text(font, line, 0, 0, color, shadow);
        graphics.pose().popMatrix();
    }

    /** One line centred on {@code centerX} at the text scale, with the font shadow like {@code centeredText}. */
    void centeredText(GuiGraphicsExtractor graphics, FormattedCharSequence line, int centerX, int y, int color) {
        if (textScale == 1.0F) {
            graphics.centeredText(font, line, centerX, y, color);
            return;
        }
        text(graphics, line, centerX - Math.round(font.width(line) * textScale) / 2, y, color, true);
    }

    /**
     * Text wrapped to {@code width} at the text scale in at most {@code maxLines} lines; what does not fit is cut from
     * the last line with an ellipsis.
     */
    List<FormattedCharSequence> wrap(FormattedText text, int width, int maxLines) {
        int unscaled = Math.max(1, (int) (width / textScale));
        List<FormattedText> lines = font.getSplitter().splitLines(text, unscaled, net.minecraft.network.chat.Style.EMPTY);
        List<FormattedCharSequence> out = new ArrayList<>();
        if (lines.isEmpty()) {
            out.add(FormattedCharSequence.EMPTY);
            return out;
        }
        int keep = Math.min(lines.size(), Math.max(1, maxLines));
        for (int i = 0; i < keep - 1; i++) {
            out.add(Language.getInstance().getVisualOrder(lines.get(i)));
        }
        FormattedText rest = keep == lines.size() ? lines.get(keep - 1) : FormattedText.composite(lines.subList(keep - 1, lines.size()));
        out.add(GuiUtil.ellipsize(font, rest, unscaled));
        return out;
    }

    /** Height of a button whose label is drawn at the text scale: 15 at 1x (the canvas toolbar). */
    public int buttonHeight() {
        return Math.max(14, fontHeight() + 6);
    }

    /** Width of a button with this label drawn at the text scale. */
    public int buttonWidth(Component label) {
        return width(label) + 10;
    }

    /** A button whose label is drawn at the text scale, for the canvas toolbar; see {@link #buttonHeight()}. */
    public boolean scaledButton(GuiGraphicsExtractor graphics, int x, int y, int width, int height, Component label, Style style, boolean enabled,
                         Runnable action) {
        if (textScale == 1.0F) {
            return button(graphics, x, y, width, height, label, style, enabled, action);
        }
        boolean hovered = enabled && clickable(graphics, x, y, x + width, y + height, label, action);
        graphics.blitSprite(GuiPipeline.TEXTURED, buttonSprite(style, enabled, hovered), x, y, width, height);
        FormattedCharSequence shown = ellipsize(label, width - 6);
        int shownWidth = Math.round(font.width(shown) * textScale);
        text(graphics, shown, x + (width - shownWidth) / 2, y + (height - Math.round(8 * textScale)) / 2, buttonTextColor(style, enabled),
                enabled && style == Style.SLATE && Theme.flag(ThemeMetric.TEXT_SHADOW));
        return hovered;
    }

    /** {@link #buttonHeight()}, or 14 for a button kept at the normal text size. */
    public int buttonHeight(boolean scaled) {
        return scaled ? buttonHeight() : 14;
    }

    /** {@link #buttonWidth(Component)}, or the width at the normal text size. */
    public int buttonWidth(Component label, boolean scaled) {
        return scaled ? buttonWidth(label) : font.width(label) + 10;
    }

    /** A {@link #scaledButton}, or a {@link #button} at the normal text size where enlarged labels do not fit. */
    public boolean button(boolean scaled, GuiGraphicsExtractor graphics, int x, int y, int width, int height, Component label, Style style,
                   boolean enabled, Runnable action) {
        return scaled ? scaledButton(graphics, x, y, width, height, label, style, enabled, action)
                : button(graphics, x, y, width, height, label, style, enabled, action);
    }

    // ------------------------------------------------------------------ widgets

    public boolean button(GuiGraphicsExtractor graphics, int x, int y, int width, int height, Component label, Style style, boolean enabled, Runnable action) {
        return button(graphics, x, y, width, height, label, label, style, enabled, action);
    }

    /** A button whose narration says more than its label, for example whom an Invite button invites. */
    public boolean button(GuiGraphicsExtractor graphics, int x, int y, int width, int height, Component label, Component narration, Style style,
                   boolean enabled, Runnable action) {
        boolean hovered = enabled && clickable(graphics, x, y, x + width, y + height, narration, action);
        graphics.blitSprite(GuiPipeline.TEXTURED, buttonSprite(style, enabled, hovered), x, y, width, height);
        int textColor = buttonTextColor(style, enabled);
        int textY = y + (height - 8) / 2;
        graphics.text(font, GuiUtil.ellipsize(font, label, width - 6), x + (width - Math.min(font.width(label), width - 6)) / 2, textY, textColor,
                enabled && style == Style.SLATE && Theme.flag(ThemeMetric.TEXT_SHADOW));
        return hovered;
    }

    private static Identifier buttonSprite(Style style, boolean enabled, boolean hovered) {
        if (!enabled) {
            return Theme.sprite(ThemeSprite.BUTTON_DISABLED);
        } else if (style == Style.GOLD) {
            return Theme.sprite(hovered ? ThemeSprite.BUTTON_GOLD_HOVERED : ThemeSprite.BUTTON_GOLD);
        }
        return Theme.sprite(hovered ? ThemeSprite.BUTTON_HOVERED : ThemeSprite.BUTTON);
    }

    private static int buttonTextColor(Style style, boolean enabled) {
        return !enabled ? Theme.color(ThemeColor.TEXT_DISABLED)
                : style == Style.GOLD ? Theme.color(ThemeColor.BUTTON_GOLD_TEXT) : Theme.color(ThemeColor.BUTTON_TEXT);
    }

    /** Width of a {@link #chip} with this label, or of a dot-only chip when {@code label} is null. */
    int chipWidth(@Nullable Component label) {
        if (textScale == 1.0F) {
            return label == null ? 13 : font.width(label) + 17;
        }
        return label == null ? chipBadgeSize() + 4 : chipBadgeSize() + 8 + width(label);
    }

    /** Height of a {@link #chip}: 13 at 1x, growing with the text scale. */
    int chipHeight() {
        return Math.max(13, Math.max(chipBadgeSize(), fontHeight()) + 4);
    }

    /** Size of a chip's state badge: 9 at 1x and smaller text, growing with larger text. */
    private int chipBadgeSize() {
        return textScale > 1.0F ? Math.round(9 * textScale) : 9;
    }

    /**
     * A toggle chip: a button with a state badge and an optional label. On chips use the gold button, like the
     * selected sidebar entry. Returns whether the mouse is over it.
     */
    boolean chip(GuiGraphicsExtractor graphics, int x, int y, @Nullable Component label, Component narration, ThemeSprite badge,
                 boolean on, Runnable action) {
        return chip(graphics, x, y, chipWidth(label), label, narration, badge, on, action);
    }

    /**
     * A chip of a given width; its label is drawn at the text scale and cut with an ellipsis when the chip is narrower
     * than {@link #chipWidth}, for example a chip that got a row of its own on a narrow canvas.
     */
    boolean chip(GuiGraphicsExtractor graphics, int x, int y, int width, @Nullable Component label, Component narration, ThemeSprite badge,
                 boolean on, Runnable action) {
        int height = chipHeight();
        boolean hovered = clickable(graphics, x, y, x + width, y + height, narration, action);
        ThemeSprite sprite = on ? (hovered ? ThemeSprite.BUTTON_GOLD_HOVERED : ThemeSprite.BUTTON_GOLD)
                : (hovered ? ThemeSprite.BUTTON_HOVERED : ThemeSprite.BUTTON);
        graphics.blitSprite(GuiPipeline.TEXTURED, Theme.sprite(sprite), x, y, width, height);
        int textColor = on ? Theme.color(ThemeColor.BUTTON_GOLD_TEXT) : Theme.color(ThemeColor.BUTTON_TEXT);
        boolean shadow = !on && Theme.flag(ThemeMetric.TEXT_SHADOW);
        if (textScale == 1.0F) {
            int badgeX = label == null ? x + 2 : x + 3;
            graphics.blitSprite(GuiPipeline.TEXTURED, Theme.sprite(badge), badgeX, y + 2, 9, 9);
            if (label != null) {
                if (width >= chipWidth(label)) {
                    graphics.text(font, label, x + 13, y + 3, textColor, shadow);
                } else {
                    graphics.text(font, GuiUtil.ellipsize(font, label, Math.max(1, width - 16)), x + 13, y + 3, textColor, shadow);
                }
            }
            return hovered;
        }
        int size = chipBadgeSize();
        int badgeX = label == null ? x + 2 : x + 3;
        graphics.blitSprite(GuiPipeline.TEXTURED, Theme.sprite(badge), badgeX, y + (height - size) / 2, size, size);
        if (label != null) {
            FormattedCharSequence shown = ellipsize(label, Math.max(1, width - size - 7));
            text(graphics, shown, x + size + 4, y + (height - Math.round(8 * textScale) + 1) / 2, textColor, shadow);
        }
        return hovered;
    }

    void closeButton(GuiGraphicsExtractor graphics, int x, int y, Runnable action) {
        boolean hovered = clickable(graphics, x, y, x + 9, y + 9, Component.translatable("questlines.narration.close"), action);
        graphics.blitSprite(GuiPipeline.TEXTURED, Theme.sprite(hovered ? ThemeSprite.CLOSE_HOVERED : ThemeSprite.CLOSE), x, y, 9, 9);
    }

    /** A state badge, the icon that shows a quest state without relying on color. */
    static void badge(GuiGraphicsExtractor graphics, ThemeSprite badge, int x, int y, int size) {
        graphics.blitSprite(GuiPipeline.TEXTURED, Theme.sprite(badge), x, y, size, size);
    }

    /**
     * A small quest node outside the canvas: the quest's shape in its state colors, its icon at {@code iconScale} and
     * the state badge in the bottom right corner.
     */
    static void questNode(GuiGraphicsExtractor graphics, QuestView quest, QuestState state, int x, int y, int size, float iconScale) {
        graphics.blitSprite(GuiPipeline.TEXTURED, Theme.shapeFill(quest.shape()), x, y, size, size, Theme.stateFill(state));
        graphics.blitSprite(GuiPipeline.TEXTURED, Theme.shapeFrame(quest.shape()), x, y, size, size, Theme.stateColor(state));
        GuiUtil.item(graphics, GuiUtil.icon(quest.icon()), x + size / 2.0F, y + size / 2.0F, iconScale);
        badge(graphics, Theme.badge(state, state == QuestState.COMPLETED && !quest.autoClaim()), x + size - 7, y + size - 7, 8);
    }
}
