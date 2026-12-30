package com.daqem.questlines.client.gui.theme;

import com.daqem.questlines.book.Appearance;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * Which theme the book uses. The pack decides the default (questline {@code theme}, then book {@code theme}, then
 * Parchment); a player's own choice wins when the book allows it. High Contrast is an accessibility theme and is always
 * allowed.
 */
public final class ThemeSelection {

    public static final Identifier PARCHMENT = Identifier.fromNamespaceAndPath("questlines", "parchment");
    public static final Identifier DARK = Identifier.fromNamespaceAndPath("questlines", "dark");
    public static final Identifier VANILLA = Identifier.fromNamespaceAndPath("questlines", "vanilla");
    public static final Identifier HIGH_CONTRAST = Identifier.fromNamespaceAndPath("questlines", "high_contrast");
    /** Built-in themes in picker order. */
    public static final List<Identifier> BUILT_IN = List.of(PARCHMENT, DARK, VANILLA, HIGH_CONTRAST);

    private ThemeSelection() {
    }

    /** The theme the pack chose for a questline (or the book when {@code questline} is null). */
    public static Identifier packChoice(Appearance book, @Nullable Appearance questline) {
        if (questline != null && questline.theme().isPresent()) {
            return questline.theme().get();
        }
        return book.theme().orElse(PARCHMENT);
    }

    /** Whether players may pick {@code theme} in this book. */
    public static boolean allowed(Appearance book, Identifier theme) {
        return book.themes().isEmpty() || book.themes().contains(theme) || theme.equals(HIGH_CONTRAST);
    }

    /**
     * @param playerChoice the client config value: a theme id, or empty for the pack's choice
     * @param installed    themes loaded from resource packs
     */
    public static Identifier choose(String playerChoice, Appearance book, @Nullable Appearance questline, Set<Identifier> installed) {
        Identifier player = parse(playerChoice);
        if (player != null && installed.contains(player) && allowed(book, player)) {
            return player;
        }
        Identifier pack = packChoice(book, questline);
        if (installed.contains(pack)) {
            return pack;
        }
        if (installed.contains(PARCHMENT)) {
            return PARCHMENT;
        }
        return VANILLA;
    }

    /** Themes the picker offers: installed and allowed, built-in themes first. */
    public static List<Identifier> options(Appearance book, Collection<Identifier> installed) {
        List<Identifier> options = new ArrayList<>();
        for (Identifier id : installed) {
            if (allowed(book, id)) {
                options.add(id);
            }
        }
        options.sort(Comparator.<Identifier>comparingInt(id -> BUILT_IN.contains(id) ? BUILT_IN.indexOf(id) : BUILT_IN.size())
                .thenComparing(Identifier::toString));
        return options;
    }

    /** A config value as a theme id; bare names are built-in themes. Null when empty or invalid. */
    public static @Nullable Identifier parse(@Nullable String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        return trimmed.contains(":") ? Identifier.tryParse(trimmed) : Identifier.tryBuild("questlines", trimmed);
    }
}
