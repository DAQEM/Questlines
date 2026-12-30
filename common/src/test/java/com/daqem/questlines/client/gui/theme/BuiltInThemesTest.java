package com.daqem.questlines.client.gui.theme;

import com.google.gson.JsonParser;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The theme files and sprites the mod ships resolve without warnings, the way the resource reload resolves them. */
class BuiltInThemesTest {

    private final List<String> warnings = new ArrayList<>();

    private Map<Identifier, ThemeDefinition> builtIn() throws IOException {
        Map<Identifier, ThemeParser.Spec> specs = new LinkedHashMap<>();
        for (Identifier id : ThemeSelection.BUILT_IN) {
            try (InputStream in = getClass().getResourceAsStream("/assets/questlines/questlines/themes/" + id.getPath() + ".json")) {
                assertNotNull(in, id.toString());
                try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                    specs.put(id, ThemeParser.parse(id, JsonParser.parseReader(reader).getAsJsonObject()));
                }
            }
        }
        return ThemeResolver.resolve(specs,
                sprite -> getClass().getResource("/assets/" + sprite.getNamespace() + "/textures/gui/sprites/" + sprite.getPath() + ".png") != null,
                (theme, message) -> warnings.add(theme + ": " + message));
    }

    @Test
    void builtInThemesResolveCleanly() throws IOException {
        Map<Identifier, ThemeDefinition> themes = builtIn();
        assertEquals(ThemeSelection.BUILT_IN.size(), themes.size());
        assertTrue(warnings.isEmpty(), warnings::toString);
    }

    @Test
    void highContrastHasItsOwnNodesAndBadgesAndTheDefaultThemeDoesNot() throws IOException {
        Map<Identifier, ThemeDefinition> themes = builtIn();
        ThemeDefinition highContrast = themes.get(ThemeSelection.HIGH_CONTRAST);
        ThemeDefinition parchment = themes.get(ThemeSelection.PARCHMENT);
        for (ThemeSprite sprite : ThemeSprite.values()) {
            if (!sprite.path.startsWith("node/") || sprite == ThemeSprite.GLOW) {
                continue;
            }
            assertEquals(Identifier.fromNamespaceAndPath("questlines", "theme/high_contrast/" + sprite.path), highContrast.sprite(sprite), sprite.path);
            // Parchment, the default look, keeps the shared node sprites.
            assertEquals(sprite.defaultSprite, parchment.sprite(sprite), sprite.path);
        }
        assertEquals(ThemeSprite.GLOW.defaultSprite, highContrast.sprite(ThemeSprite.GLOW));
    }

    @Test
    void editorPalettesKeepTheDefaultThemesEditorAndTheirOwnContrast() throws IOException {
        Map<Identifier, ThemeDefinition> themes = builtIn();
        ThemeDefinition parchment = themes.get(ThemeSelection.PARCHMENT);
        // Parchment sets no editor palette: today's editor surfaces and the theme's own text and gold.
        assertEquals(ThemeColor.EDITOR_BACKGROUND.defaultValue, parchment.color(ThemeColor.EDITOR_BACKGROUND));
        assertEquals(parchment.color(ThemeColor.TEXT_MUTED), parchment.color(ThemeColor.EDITOR_TEXT_MUTED));
        assertEquals(parchment.color(ThemeColor.GOLD), parchment.color(ThemeColor.EDITOR_ACCENT));
        for (Identifier id : List.of(ThemeSelection.DARK, ThemeSelection.HIGH_CONTRAST)) {
            ThemeDefinition theme = themes.get(id);
            assertNotEquals(ThemeColor.EDITOR_BACKGROUND.defaultValue, theme.color(ThemeColor.EDITOR_BACKGROUND), id.toString());
            for (ThemeColor text : List.of(ThemeColor.EDITOR_TEXT, ThemeColor.EDITOR_TEXT_MUTED, ThemeColor.EDITOR_TEXT_DIM, ThemeColor.EDITOR_ACCENT)) {
                for (ThemeColor surface : List.of(ThemeColor.EDITOR_BACKGROUND, ThemeColor.EDITOR_PANEL, ThemeColor.EDITOR_BAR)) {
                    double today = contrast(text.follows == null ? text.defaultValue : themes.get(id).color(text.follows), surface.defaultValue);
                    double now = contrast(theme.color(text), theme.color(surface));
                    assertTrue(now >= today, id + " " + text.key + " on " + surface.key + ": " + now + " < " + today);
                }
            }
        }
    }

    /** WCAG contrast ratio of two opaque colors. */
    private static double contrast(int a, int b) {
        double la = luminance(a);
        double lb = luminance(b);
        return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
    }

    private static double luminance(int color) {
        return 0.2126 * channel(color >> 16) + 0.7152 * channel(color >> 8) + 0.0722 * channel(color);
    }

    private static double channel(int value) {
        double c = (value & 0xFF) / 255.0;
        return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }
}
