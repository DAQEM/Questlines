package com.daqem.questlines.client.gui.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FieldTextTest {

    private final List<Component> errors = new ArrayList<>();

    private JsonElement parse(String input, String type) {
        return FieldText.parse(input, type, errors, new JsonObject());
    }

    private JsonElement parse(String input, String type, String schema) {
        return FieldText.parse(input, type, errors, JsonParser.parseString(schema).getAsJsonObject());
    }

    private String onlyError() {
        assertEquals(1, errors.size(), errors.toString());
        TranslatableContents contents = (TranslatableContents) errors.getFirst().getContents();
        return contents.getKey() + List.of(contents.getArgs());
    }

    @Test
    void textShowsStringsBareAndEverythingElseAsJson() {
        assertEquals("", FieldText.text(null));
        assertEquals("", FieldText.text(JsonNull.INSTANCE));
        assertEquals("minecraft:stone", FieldText.text(new JsonPrimitive("minecraft:stone")));
        assertEquals("3", FieldText.text(new JsonPrimitive(3)));
        assertEquals("true", FieldText.text(new JsonPrimitive(true)));
        assertEquals("{\"a\":[1,\"b\"]}", FieldText.text(JsonParser.parseString("{\"a\": [1, \"b\"]}")));
    }

    @Test
    void emptyInputResetsTheField() {
        assertNull(parse("", "string"));
        assertNull(parse("   ", "integer"));
        assertTrue(errors.isEmpty());
    }

    @Test
    void readsIntegersAndNumbers() {
        assertEquals(new JsonPrimitive(12L), parse(" 12 ", "integer"));
        assertEquals(new JsonPrimitive(12L), parse("12.0", "integer"));
        assertEquals(new JsonPrimitive(1.5), parse("1.5", "number"));
        assertTrue(errors.isEmpty());
    }

    @Test
    void rejectsMalformedNumbers() {
        assertNull(parse("1.5", "integer"));
        assertEquals("questlines.editor.error.format[integer]", onlyError());
        errors.clear();
        assertNull(parse("ten", "number"));
        assertEquals("questlines.editor.error.format[number]", onlyError());
        errors.clear();
        assertNull(parse("NaN", "number"));
        assertEquals("questlines.editor.error.format[number]", onlyError());
    }

    @Test
    void enforcesTheSchemaBounds() {
        String schema = "{\"minimum\": 1, \"maximum\": 64}";
        assertEquals(new JsonPrimitive(1L), parse("1", "integer", schema));
        assertEquals(new JsonPrimitive(64L), parse("64", "integer", schema));
        assertTrue(errors.isEmpty());

        assertNull(parse("0", "integer", schema));
        assertEquals("questlines.editor.error.minimum[1]", onlyError());
        errors.clear();
        assertNull(parse("64.5", "number", schema));
        assertEquals("questlines.editor.error.maximum[64]", onlyError());
    }

    @Test
    void readsJsonLookingTextAsJson() {
        assertEquals(JsonParser.parseString("{\"id\": \"x\"}"), parse("{\"id\": \"x\"}", "string"));
        assertEquals(JsonParser.parseString("[1, 2]"), parse("[1, 2]", null));
        assertTrue(errors.isEmpty());

        assertNull(parse("{broken", null));
        assertEquals("questlines.editor.error.format[json]", onlyError());
    }

    @Test
    void wrapsASingleValueTypedIntoAnArrayField() {
        JsonArray wrapped = new JsonArray();
        wrapped.add("minecraft:stone");
        assertEquals(wrapped, parse("\"minecraft:stone\"", "array"));
        assertEquals(JsonParser.parseString("[\"a\", \"b\"]"), parse("[\"a\", \"b\"]", "array"));
        assertTrue(errors.isEmpty());
    }

    @Test
    void readsBooleansAndKeepsOtherTextAsTyped() {
        assertEquals(new JsonPrimitive(true), parse("true", "boolean"));
        assertEquals(new JsonPrimitive(false), parse(" false ", null));
        assertEquals(new JsonPrimitive(" Gather wood "), parse(" Gather wood ", "string"), "strings keep their spaces");
        assertTrue(errors.isEmpty());
    }
}
