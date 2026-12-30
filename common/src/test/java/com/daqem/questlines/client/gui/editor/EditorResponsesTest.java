package com.daqem.questlines.client.gui.editor;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EditorResponsesTest {

    @Test
    void objectsKeepsOnlyTheObjectsOfAnArray() {
        List<JsonObject> objects = EditorResponses.objects(JsonParser.parseString("""
                [{"id": "a"}, 3, "text", null, [1], {"id": "b", "name": "Two"}]
                """));
        assertEquals(List.of("a", "b"), objects.stream().map(object -> object.get("id").getAsString()).toList());
        assertEquals("Two", objects.get(1).get("name").getAsString());
    }

    @Test
    void anythingButAnArrayReadsAsEmpty() {
        assertEquals(List.of(), EditorResponses.objects(null));
        assertEquals(List.of(), EditorResponses.objects(JsonParser.parseString("{\"id\": \"a\"}")));
        assertEquals(List.of(), EditorResponses.objects(JsonParser.parseString("\"conflicts\"")));
        assertEquals(List.of(), EditorResponses.objects(JsonParser.parseString("[]")));
    }
}
