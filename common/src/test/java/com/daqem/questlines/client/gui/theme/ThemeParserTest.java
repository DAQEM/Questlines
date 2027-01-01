package com.daqem.questlines.client.gui.theme;

import com.daqem.questlines.progress.QuestState;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ThemeParserTest {

    private static final Identifier ID = Identifier.fromNamespaceAndPath("pack", "space");

    private static ThemeParser.Spec parse(String json) {
        JsonObject object = JsonParser.parseString(json).getAsJsonObject();
        return ThemeParser.parse(ID, object);
    }

    @Test
    void readsColorFormats() {
        assertEquals(0xFFFF0000, ThemeParser.color(new JsonPrimitive("#F00")));
        assertEquals(0xFF102030, ThemeParser.color(new JsonPrimitive("#102030")));
        assertEquals(0x80102030, ThemeParser.color(new JsonPrimitive("#80102030")));
        assertEquals(0xFF102030, ThemeParser.color(new JsonPrimitive("0x102030")));
        assertEquals(0xFF000010, ThemeParser.color(new JsonPrimitive(16)));
        assertNull(ThemeParser.color(new JsonPrimitive("blue")));
        assertNull(ThemeParser.color(new JsonPrimitive("#12345")));
    }

    @Test
    void readsTokensAndNestedStates() {
        ThemeParser.Spec spec = parse("""
                {"name": "Space", "parent": "dark",
                 "colors": {"text_dark": "#E0E0FF", "states": {"locked": {"ring": "#808080", "fill": "#101010"}}},
                 "metrics": {"edge_width": 3, "grid": false}}""");
        assertEquals("Space", spec.name());
        assertEquals(Optional.of(Identifier.fromNamespaceAndPath("questlines", "dark")), spec.parent());
        assertEquals(0xFFE0E0FF, spec.colors().get(ThemeColor.TEXT_DARK));
        assertEquals(0xFF808080, spec.colors().get(ThemeColor.STATE_LOCKED_RING));
        assertEquals(0xFF101010, spec.colors().get(ThemeColor.STATE_LOCKED_FILL));
        assertEquals(3, spec.metrics().get(ThemeMetric.EDGE_WIDTH));
        assertEquals(0, spec.metrics().get(ThemeMetric.GRID));
        assertTrue(spec.warnings().isEmpty(), spec.warnings()::toString);
    }

    @Test
    void stateTokensUseNestedKeys() {
        assertEquals("states.completed.ring", ThemeColor.STATE_COMPLETED_RING.key);
        assertEquals(ThemeColor.STATE_FAILED_FILL, ThemeColor.byKey("states.failed.fill"));
        assertEquals(ThemeColor.STATE_ACTIVE_RING, ThemeColor.ring(QuestState.ACTIVE));
        assertEquals(ThemeColor.STATE_CLAIMED_FILL, ThemeColor.fill(QuestState.CLAIMED));
    }

    @Test
    void spritePrefixAndOverrides() {
        ThemeParser.Spec prefixOnly = parse("{\"sprites\": \"theme/space\"}");
        assertEquals(Optional.of(Identifier.fromNamespaceAndPath("pack", "theme/space")), prefixOnly.spritePrefix());

        ThemeParser.Spec object = parse("{\"sprites\": {\"prefix\": \"other:theme/x\", \"book/frame\": \"my_frame\"}}");
        assertEquals(Optional.of(Identifier.fromNamespaceAndPath("other", "theme/x")), object.spritePrefix());
        assertEquals(Identifier.fromNamespaceAndPath("pack", "my_frame"), object.sprites().get(ThemeSprite.FRAME));
    }

    @Test
    void problemsAreWarningsNotFailures() {
        ThemeParser.Spec spec = parse("""
                {"parent": "pack:space",
                 "colors": {"text_dark": "nope", "no_such_color": "#FFF"},
                 "metrics": {"edge_width": 99, "wobble": 1},
                 "sprites": {"book/nothing": "x"}}""");
        assertEquals(Optional.empty(), spec.parent());
        assertTrue(spec.colors().isEmpty());
        // Out of range metrics are clamped to the allowed range.
        assertEquals(ThemeMetric.EDGE_WIDTH.max, spec.metrics().get(ThemeMetric.EDGE_WIDTH));
        assertTrue(spec.warnings().size() >= 5, spec.warnings()::toString);
    }

    @Test
    void readsTheOptionalEditorPaletteAndNodeSprites() {
        ThemeParser.Spec spec = parse("""
                {"colors": {"editor": {"panel": "#22242C", "text": "#E4E5EC", "accent": "#E0B65A", "selection": "#805AA2E2",
                                       "glow": "#FFFFFF"}},
                 "sprites": {"node/circle_frame": "pack:round", "node/check": "pack:tick"}}""");
        assertEquals(0xFF22242C, spec.colors().get(ThemeColor.EDITOR_PANEL));
        assertEquals(0xFFE4E5EC, spec.colors().get(ThemeColor.EDITOR_TEXT));
        assertEquals(0xFFE0B65A, spec.colors().get(ThemeColor.EDITOR_ACCENT));
        assertEquals(0x805AA2E2, spec.colors().get(ThemeColor.EDITOR_SELECTION));
        assertEquals(4, spec.colors().size());
        assertEquals("editor.text_muted", ThemeColor.EDITOR_TEXT_MUTED.key);
        assertEquals(ThemeColor.EDITOR_TEXT_MUTED, ThemeColor.byKey("editor.text_muted"));
        assertTrue(spec.warnings().stream().anyMatch(message -> message.contains("editor.glow")), spec.warnings()::toString);
        assertEquals(Identifier.fromNamespaceAndPath("pack", "round"), spec.sprites().get(ThemeSprite.CIRCLE_FRAME));
        assertEquals(Identifier.fromNamespaceAndPath("pack", "tick"), spec.sprites().get(ThemeSprite.BADGE_CHECK));
    }
}
