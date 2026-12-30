package com.daqem.questlines.editor;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JsonStringsTest {

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    @Test
    void visitsEveryStringWithItsPathAndKey() {
        JsonObject doc = json("""
                {"title": "Wood", "count": 3, "objectives": [{"item": "oak_log", "tags": ["a", "b"]}], "flag": true}
                """);
        List<String> seen = new ArrayList<>();
        JsonStrings.walk(doc, value -> {
            seen.add(value.path() + "=" + value.text() + " @" + value.key());
            return null;
        });
        assertEquals(List.of("title=Wood @title", "objectives[0].item=oak_log @item", "objectives[0].tags[0]=a @tags",
                "objectives[0].tags[1]=b @tags"), seen);
    }

    @Test
    void writesBackChangedValuesOnly() {
        JsonObject doc = json("""
                {"title": "old", "list": ["old", "keep"], "nested": {"text": "old"}}
                """);
        JsonStrings.walk(doc, value -> value.text().equals("old") ? "new" : null);
        assertEquals(json("""
                {"title": "new", "list": ["new", "keep"], "nested": {"text": "new"}}
                """), doc);
    }

    @Test
    void knowsTheKeysAboveAValue() {
        JsonObject doc = json("""
                {"description": {"pages": ["one"]}, "item": "stone"}
                """);
        List<JsonStrings.Value> values = new ArrayList<>();
        JsonStrings.walk(doc, value -> {
            values.add(value);
            return null;
        });
        assertEquals(List.of("description", "pages"), values.get(0).keys());
        assertTrue(values.get(0).below(Set.of("description")));
        assertEquals("pages", values.get(0).key());
        assertFalse(values.get(1).below(Set.of("description")));
    }

    @Test
    void topLevelListsHaveNoKey() {
        List<String> keys = new ArrayList<>();
        JsonStrings.walk(JsonParser.parseString("[\"a\", [\"b\"]]"), value -> {
            keys.add(value.path() + ":" + value.key());
            return null;
        });
        assertEquals(List.of("[0]:", "[1][0]:"), keys);
    }
}
