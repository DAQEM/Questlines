package com.daqem.questlines.client.gui.theme;

import com.daqem.questlines.book.Appearance;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static com.daqem.questlines.client.gui.theme.ThemeSelection.DARK;
import static com.daqem.questlines.client.gui.theme.ThemeSelection.HIGH_CONTRAST;
import static com.daqem.questlines.client.gui.theme.ThemeSelection.PARCHMENT;
import static com.daqem.questlines.client.gui.theme.ThemeSelection.VANILLA;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ThemeSelectionTest {

    private static final Identifier SPACE = Identifier.fromNamespaceAndPath("pack", "space");
    private static final Set<Identifier> INSTALLED = Set.of(PARCHMENT, DARK, VANILLA, HIGH_CONTRAST, SPACE);

    private static Appearance theme(Identifier theme, Identifier... allowed) {
        return new Appearance(Optional.ofNullable(theme), List.of(allowed), Optional.empty());
    }

    @Test
    void parchmentIsTheDefault() {
        assertEquals(PARCHMENT, ThemeSelection.choose("", Appearance.NONE, null, INSTALLED));
        // Without the built-in theme files (a broken resource pack) the code defaults remain.
        assertEquals(VANILLA, ThemeSelection.choose("", Appearance.NONE, null, Set.of()));
    }

    @Test
    void questlineThemeBeatsBookTheme() {
        Appearance book = theme(DARK);
        assertEquals(DARK, ThemeSelection.choose("", book, Appearance.NONE, INSTALLED));
        assertEquals(SPACE, ThemeSelection.choose("", book, theme(SPACE), INSTALLED));
        // A theme the client does not have falls back to Parchment.
        assertEquals(PARCHMENT, ThemeSelection.choose("", theme(Identifier.fromNamespaceAndPath("pack", "gone")), null, INSTALLED));
    }

    @Test
    void playerChoiceMustBeAllowed() {
        assertEquals(VANILLA, ThemeSelection.choose("vanilla", Appearance.NONE, theme(SPACE), INSTALLED));
        assertEquals(SPACE, ThemeSelection.choose("pack:space", Appearance.NONE, null, INSTALLED));
        Appearance restricted = theme(SPACE, SPACE, DARK);
        assertEquals(DARK, ThemeSelection.choose("dark", restricted, null, INSTALLED));
        assertEquals(SPACE, ThemeSelection.choose("vanilla", restricted, null, INSTALLED));
        // High contrast is an accessibility setting and always allowed.
        assertEquals(HIGH_CONTRAST, ThemeSelection.choose("high_contrast", restricted, null, INSTALLED));
        assertEquals(SPACE, ThemeSelection.choose("not a theme!", restricted, null, INSTALLED));
    }

    @Test
    void optionsListBuiltInsFirst() {
        assertEquals(List.of(PARCHMENT, DARK, VANILLA, HIGH_CONTRAST, SPACE), ThemeSelection.options(Appearance.NONE, INSTALLED));
        assertEquals(List.of(DARK, HIGH_CONTRAST, SPACE), ThemeSelection.options(theme(null, SPACE, DARK), INSTALLED));
    }

    @Test
    void parsesConfigValues() {
        assertNull(ThemeSelection.parse(""));
        assertNull(ThemeSelection.parse("  "));
        assertEquals(DARK, ThemeSelection.parse(" dark "));
        assertEquals(SPACE, ThemeSelection.parse("pack:space"));
    }
}
