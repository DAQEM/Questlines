package com.daqem.questlines.client.gui.theme;

import com.google.gson.JsonParser;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ThemeResolverTest {

    private final Map<Identifier, ThemeParser.Spec> specs = new LinkedHashMap<>();
    private final List<String> warnings = new ArrayList<>();

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("questlines", path);
    }

    private void theme(String name, String json) {
        specs.put(id(name), ThemeParser.parse(id(name), JsonParser.parseString(json).getAsJsonObject()));
    }

    private Map<Identifier, ThemeDefinition> resolve(Set<Identifier> sprites) {
        return ThemeResolver.resolve(specs, sprites::contains, (theme, message) -> warnings.add(theme + ": " + message));
    }

    @Test
    void childrenInheritFromParents() {
        theme("base", "{\"colors\": {\"text_dark\": \"#111111\", \"gold\": \"#222222\"}, \"metrics\": {\"edge_width\": 4}}");
        theme("child", "{\"parent\": \"base\", \"colors\": {\"gold\": \"#333333\"}}");
        Map<Identifier, ThemeDefinition> themes = resolve(Set.of());
        ThemeDefinition child = themes.get(id("child"));
        assertEquals(0xFF111111, child.color(ThemeColor.TEXT_DARK));
        assertEquals(0xFF333333, child.color(ThemeColor.GOLD));
        assertEquals(4, child.metric(ThemeMetric.EDGE_WIDTH));
        // Tokens nobody set keep the defaults.
        assertEquals(ThemeColor.BAR_FILL.defaultValue, child.color(ThemeColor.BAR_FILL));
        assertEquals(ThemeMetric.BORDER.defaultValue, child.metric(ThemeMetric.BORDER));
        assertTrue(warnings.isEmpty(), warnings::toString);
    }

    @Test
    void parentLoopsAndUnknownParentsFallBackToDefaults() {
        theme("a", "{\"parent\": \"b\", \"colors\": {\"gold\": \"#010101\"}}");
        theme("b", "{\"parent\": \"a\"}");
        theme("orphan", "{\"parent\": \"missing\"}");
        Map<Identifier, ThemeDefinition> themes = resolve(Set.of());
        assertEquals(3, themes.size());
        assertEquals(0xFF010101, themes.get(id("a")).color(ThemeColor.GOLD));
        assertEquals(ThemeColor.TEXT_DARK.defaultValue, themes.get(id("orphan")).color(ThemeColor.TEXT_DARK));
        assertTrue(warnings.stream().anyMatch(message -> message.contains("loops")), warnings::toString);
        assertTrue(warnings.stream().anyMatch(message -> message.contains("unknown parent")), warnings::toString);
    }

    @Test
    void spritesFallBackWhenMissing() {
        theme("base", "{\"sprites\": \"questlines:theme/base\"}");
        theme("child", "{\"parent\": \"base\", \"sprites\": {\"prefix\": \"questlines:theme/child\", \"book/inset\": \"questlines:gone\"}}");
        Identifier baseFrame = id("theme/base/book/frame");
        Identifier basePaper = id("theme/base/book/paper");
        Identifier childPaper = id("theme/child/book/paper");
        Map<Identifier, ThemeDefinition> themes = resolve(Set.of(baseFrame, basePaper, childPaper));
        ThemeDefinition base = themes.get(id("base"));
        ThemeDefinition child = themes.get(id("child"));
        assertEquals(baseFrame, base.sprite(ThemeSprite.FRAME));
        // Not drawn by the theme: the built-in sprite.
        assertEquals(ThemeSprite.BUTTON.defaultSprite, base.sprite(ThemeSprite.BUTTON));
        assertEquals(childPaper, child.sprite(ThemeSprite.PAPER));
        // The child has no frame of its own and keeps its parent's.
        assertEquals(baseFrame, child.sprite(ThemeSprite.FRAME));
        assertEquals(ThemeSprite.INSET.defaultSprite, child.sprite(ThemeSprite.INSET));
        assertTrue(warnings.stream().anyMatch(message -> message.contains("does not exist")), warnings::toString);
    }

    @Test
    void defaultsAreTheClassicLook() {
        assertEquals(id("vanilla"), ThemeDefinition.DEFAULTS.id());
        for (ThemeColor color : ThemeColor.values()) {
            assertEquals(color.defaultValue, ThemeDefinition.DEFAULTS.color(color), color.name());
        }
    }

    @Test
    void editorPaletteFollowsTheBookTokensUntilAThemeSetsIt() {
        theme("plain", "{}");
        theme("light", "{\"colors\": {\"text_light\": \"#101010\", \"gold\": \"#202020\"}}");
        theme("styled", "{\"parent\": \"light\", \"colors\": {\"editor\": {\"text\": \"#303030\", \"panel\": \"#404040\"}}}");
        theme("restyled", "{\"parent\": \"styled\", \"colors\": {\"text_light\": \"#505050\", \"gold\": \"#606060\"}}");
        Map<Identifier, ThemeDefinition> themes = resolve(Set.of());

        // Without an editor palette the editor keeps today's colors: its own surfaces and the theme's text tokens.
        ThemeDefinition plain = themes.get(id("plain"));
        assertEquals(0xFF2B2420, plain.color(ThemeColor.EDITOR_BACKGROUND));
        assertEquals(0xFF3A322C, plain.color(ThemeColor.EDITOR_PANEL));
        assertEquals(0xF0201C1A, plain.color(ThemeColor.EDITOR_DIALOG));
        assertEquals(ThemeColor.TEXT_LIGHT.defaultValue, plain.color(ThemeColor.EDITOR_TEXT));
        assertEquals(ThemeColor.TEXT_MUTED.defaultValue, plain.color(ThemeColor.EDITOR_TEXT_MUTED));
        assertEquals(ThemeColor.TEXT_DISABLED.defaultValue, plain.color(ThemeColor.EDITOR_TEXT_DIM));
        assertEquals(ThemeColor.GOLD.defaultValue, plain.color(ThemeColor.EDITOR_ACCENT));
        assertEquals(ThemeColor.GOLD_DARK.defaultValue, plain.color(ThemeColor.EDITOR_ACCENT_DARK));

        ThemeDefinition light = themes.get(id("light"));
        assertEquals(0xFF101010, light.color(ThemeColor.EDITOR_TEXT));
        assertEquals(0xFF202020, light.color(ThemeColor.EDITOR_ACCENT));

        ThemeDefinition styled = themes.get(id("styled"));
        assertEquals(0xFF303030, styled.color(ThemeColor.EDITOR_TEXT));
        assertEquals(0xFF404040, styled.color(ThemeColor.EDITOR_PANEL));
        assertEquals(0xFF202020, styled.color(ThemeColor.EDITOR_ACCENT));

        // A child keeps the editor text its parent set, while unset tokens follow the child's own book colors.
        ThemeDefinition restyled = themes.get(id("restyled"));
        assertEquals(0xFF303030, restyled.color(ThemeColor.EDITOR_TEXT));
        assertEquals(0xFF404040, restyled.color(ThemeColor.EDITOR_PANEL));
        assertEquals(0xFF606060, restyled.color(ThemeColor.EDITOR_ACCENT));
        assertTrue(warnings.isEmpty(), warnings::toString);
    }

    @Test
    void nodeFramesAndBadgesComeFromTheThemeWithAFallback() {
        theme("round", "{\"sprites\": \"questlines:theme/round\"}");
        theme("child", "{\"parent\": \"round\"}");
        Identifier frame = id("theme/round/node/circle_frame");
        Identifier check = id("theme/round/node/check");
        Map<Identifier, ThemeDefinition> themes = resolve(Set.of(frame, check));
        for (ThemeDefinition theme : List.of(themes.get(id("round")), themes.get(id("child")))) {
            assertEquals(frame, theme.sprite(ThemeSprite.CIRCLE_FRAME));
            assertEquals(check, theme.sprite(ThemeSprite.BADGE_CHECK));
            // Shapes and badges the theme does not draw keep the built-in sprites.
            assertEquals(ThemeSprite.CIRCLE_FILL.defaultSprite, theme.sprite(ThemeSprite.CIRCLE_FILL));
            assertEquals(ThemeSprite.HEXAGON_FRAME.defaultSprite, theme.sprite(ThemeSprite.HEXAGON_FRAME));
            assertEquals(ThemeSprite.BADGE_LOCK.defaultSprite, theme.sprite(ThemeSprite.BADGE_LOCK));
        }
    }
}
