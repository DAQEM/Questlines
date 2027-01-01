package com.daqem.questlines.editor;

import com.daqem.arc.api.definition.ArcField;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArcCatalogTest {

    private static ArcField field(String name, ArcField.Type type, boolean list, Double min, Double max,
                                  List<String> choices, Identifier registry, List<ArcField> children) {
        return new ArcField(name, "arc.field." + name, "arc.field." + name + ".description", type, list, true,
                new JsonPrimitive(1), null, min, max, choices, registry, false, children);
    }

    @Test
    void mapsArcFieldMetadataToInspectorSchema() {
        JsonObject fields = ArcCatalog.fields(List.of(
                field("level", ArcField.Type.INTEGER, false, 0.0, 100.0, List.of(), null, List.of()),
                field("comparison", ArcField.Type.ENUM, false, null, null, List.of(">=", "<"), null, List.of()),
                field("items", ArcField.Type.ITEM, true, null, null, List.of(), null, List.of()),
                field("entity", ArcField.Type.IDENTIFIER, false, null, null, List.of(), Identifier.parse("minecraft:entity_type"), List.of()),
                field("area", ArcField.Type.OBJECT, false, null, null, List.of(),
                        null, List.of(field("radius", ArcField.Type.NUMBER, false, null, null, List.of(), null, List.of())))));

        JsonObject level = fields.getAsJsonObject("level");
        assertEquals("integer", level.get("type").getAsString());
        assertEquals(0, level.get("minimum").getAsInt());
        assertEquals(100, level.get("maximum").getAsInt());
        assertTrue(level.get("x-required").getAsBoolean());
        assertEquals(1, level.get("default").getAsInt());

        assertEquals(2, fields.getAsJsonObject("comparison").getAsJsonArray("enum").size());

        JsonObject items = fields.getAsJsonObject("items");
        assertEquals("array", items.get("type").getAsString());
        assertEquals("item", items.getAsJsonObject("items").get("x-picker").getAsString());

        assertEquals("entity", fields.getAsJsonObject("entity").get("x-picker").getAsString());
        assertEquals("number", fields.getAsJsonObject("area").getAsJsonObject("properties")
                .getAsJsonObject("radius").get("type").getAsString());
    }

    @Test
    void attachesSuggestionsToMatchingFieldsOnly() {
        JsonObject fields = ArcCatalog.fields(List.of(
                field("job", ArcField.Type.IDENTIFIER, false, null, null, List.of(), null, List.of()),
                field("amount", ArcField.Type.INTEGER, false, 1.0, null, List.of(), null, List.of())));

        ArcCatalog.attachSuggestions(fields, "job", List.of("jobsplus:miner", "jobsplus:lumberjack"));
        ArcCatalog.attachSuggestions(fields, "powerup", List.of("jobsplus:miner/haste"));
        ArcCatalog.attachSuggestions(fields, "amount", List.of());

        assertEquals(2, fields.getAsJsonObject("job").getAsJsonArray("x-suggestions").size());
        assertEquals("jobsplus:miner", fields.getAsJsonObject("job").getAsJsonArray("x-suggestions").get(0).getAsString());
        assertTrue(!fields.getAsJsonObject("amount").has("x-suggestions"));
        assertTrue(!fields.has("powerup"));
    }
}
