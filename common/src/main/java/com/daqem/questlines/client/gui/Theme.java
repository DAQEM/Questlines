package com.daqem.questlines.client.gui;

import com.daqem.questlines.book.QuestShape;
import com.daqem.questlines.client.gui.theme.ThemeColor;
import com.daqem.questlines.client.gui.theme.ThemeDefinition;
import com.daqem.questlines.client.gui.theme.ThemeManager;
import com.daqem.questlines.client.gui.theme.ThemeMetric;
import com.daqem.questlines.client.gui.theme.ThemeSprite;
import com.daqem.questlines.progress.QuestState;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Sprites, colors and metrics of the quest book UI, read from the active theme (see {@link ThemeManager}). Screens
 * {@link #enter} the theme they draw with and {@link #restore} the previous one afterwards; outside of that the book's
 * theme is used.
 */
public final class Theme {

    private static @Nullable ThemeDefinition active;

    private Theme() {
    }

    public static ThemeDefinition active() {
        ThemeDefinition current = active;
        return current != null ? current : ThemeManager.forBook();
    }

    /** Draws with {@code theme} until {@link #restore}; returns the theme to restore. */
    public static @Nullable ThemeDefinition enter(ThemeDefinition theme) {
        ThemeDefinition previous = active;
        active = theme;
        return previous;
    }

    public static void restore(@Nullable ThemeDefinition previous) {
        active = previous;
    }

    public static int color(ThemeColor token) {
        return active().color(token);
    }

    /** A color token with its alpha replaced, for translucent fills such as the editor's box selection. */
    public static int color(ThemeColor token, int alpha) {
        return (active().color(token) & 0x00FFFFFF) | (alpha & 0xFF) << 24;
    }

    public static Identifier sprite(ThemeSprite token) {
        return active().sprite(token);
    }

    public static int metric(ThemeMetric token) {
        return active().metric(token);
    }

    public static boolean flag(ThemeMetric token) {
        return active().metric(token) != 0;
    }

    public static Identifier shapeFrame(QuestShape shape) {
        return sprite(ThemeSprite.frame(shape));
    }

    public static Identifier shapeFill(QuestShape shape) {
        return sprite(ThemeSprite.fill(shape));
    }

    /** Diamonds are drawn larger so that an item icon still fits inside. */
    public static float shapeScale(QuestShape shape) {
        return shape == QuestShape.DIAMOND ? 1.25F : 1.0F;
    }

    /** Ring color of a node, also used for state chips. */
    public static int stateColor(QuestState state) {
        return color(ThemeColor.ring(state));
    }

    /** Inner color of a node. */
    public static int stateFill(QuestState state) {
        return color(ThemeColor.fill(state));
    }

    /**
     * The badge that marks a state, so state is never shown by color alone: a padlock (locked), "!" (available),
     * an hourglass (in progress), a gift (rewards to claim), a check (done), a "no entry" sign (excluded) and a cross
     * (failed).
     */
    public static ThemeSprite badge(QuestState state, boolean claimable) {
        return switch (state) {
            case LOCKED -> ThemeSprite.BADGE_LOCK;
            case AVAILABLE -> ThemeSprite.BADGE_ALERT;
            case ACTIVE -> ThemeSprite.BADGE_ACTIVE;
            case COMPLETED -> claimable ? ThemeSprite.BADGE_CLAIM : ThemeSprite.BADGE_CHECK;
            case CLAIMED -> ThemeSprite.BADGE_CHECK;
            case EXCLUDED -> ThemeSprite.BADGE_EXCLUDED;
            case FAILED -> ThemeSprite.BADGE_FAILED;
        };
    }

    public static String stateKey(QuestState state) {
        return "questlines.screen.state." + switch (state) {
            case LOCKED -> "locked";
            case AVAILABLE -> "available";
            case ACTIVE -> "active";
            case COMPLETED -> "completed";
            case CLAIMED -> "claimed";
            case EXCLUDED -> "excluded";
            case FAILED -> "failed";
        };
    }
}
