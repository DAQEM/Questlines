package com.daqem.questlines.client.gui.theme;

import com.daqem.questlines.book.parse.ParseContext;
import com.daqem.uilib.gui.Theme;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.Map;

/**
 * A fully resolved theme: every token has a value, inherited from the parent theme or the defaults when the theme file
 * does not set it. Immutable.
 */
public final class ThemeDefinition {

    /** The original Questlines look; every token at its default. Used when no theme resource could be loaded. */
    public static final ThemeDefinition DEFAULTS = new ThemeDefinition(Identifier.fromNamespaceAndPath("questlines", "vanilla"),
            null, defaultColors(), new boolean[ThemeColor.values().length], defaultSprites(), defaultMetrics());

    private final Identifier id;
    private final @Nullable String nameFallback;
    private final int[] colors;
    /** Colors some theme in the chain set; the others keep their default or follow {@link ThemeColor#follows}. */
    private final boolean[] explicitColors;
    private final Identifier[] sprites;
    private final int[] metrics;

    ThemeDefinition(Identifier id, @Nullable String nameFallback, int[] colors, boolean[] explicitColors,
                    Identifier[] sprites, int[] metrics) {
        this.id = id;
        this.nameFallback = nameFallback;
        this.colors = colors;
        this.explicitColors = explicitColors;
        this.sprites = sprites;
        this.metrics = metrics;
    }

    public Identifier id() {
        return id;
    }

    /** Lang key {@code questlines.theme.<namespace>.<path>}, falling back to the file's {@code name} or the id. */
    public Component name() {
        String fallback = nameFallback != null ? nameFallback
                : ParseContext.prettify(id.getPath());
        return Component.translatableWithFallback("questlines.theme." + id.getNamespace() + "." + id.getPath().replace('/', '.'), fallback);
    }

    public int color(ThemeColor token) {
        return colors[token.ordinal()];
    }

    public Identifier sprite(ThemeSprite token) {
        return sprites[token.ordinal()];
    }

    public int metric(ThemeMetric token) {
        return metrics[token.ordinal()];
    }

    /** A UILib palette with this theme's colors, for UILib popups and pickers drawn over the book. */
    public Theme toUiLib() {
        return new Theme(color(ThemeColor.SEARCH_BACKGROUND), color(ThemeColor.SIDEBAR_BAR_BACKGROUND),
                color(ThemeColor.SEARCH_BORDER), color(ThemeColor.TEXT_WHITE), color(ThemeColor.GOLD), 0xFFFF8585, Map.of());
    }

    int[] colors() {
        return colors.clone();
    }

    boolean[] explicitColors() {
        return explicitColors.clone();
    }

    Identifier[] sprites() {
        return sprites.clone();
    }

    int[] metrics() {
        return metrics.clone();
    }

    private static int[] defaultColors() {
        return Arrays.stream(ThemeColor.values()).mapToInt(color -> color.defaultValue).toArray();
    }

    private static Identifier[] defaultSprites() {
        return Arrays.stream(ThemeSprite.values()).map(sprite -> sprite.defaultSprite).toArray(Identifier[]::new);
    }

    private static int[] defaultMetrics() {
        return Arrays.stream(ThemeMetric.values()).mapToInt(metric -> metric.defaultValue).toArray();
    }

    @Override
    public String toString() {
        return "Theme[" + id + "]";
    }
}
