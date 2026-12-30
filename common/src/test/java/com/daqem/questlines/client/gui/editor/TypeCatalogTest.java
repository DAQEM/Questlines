package com.daqem.questlines.client.gui.editor;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TypeCatalogTest {

    private final TypeCatalog catalog = new TypeCatalog(JsonParser.parseString("""
            {"OBJECTIVE": {"item": {"item": {"type": "string"}}, "kill": {"entity": {"type": "string"}, "count": {"type": "integer"}}},
             "REWARD": {"xp": {"amount": {"type": "integer", "minimum": 0}}}}
            """).getAsJsonObject());

    @Test
    void listsTheTypesOfAGroupInOrder() {
        assertEquals(List.of("item", "kill"), catalog.types("OBJECTIVE"));
        assertEquals(List.of("xp"), catalog.types("REWARD"));
        assertEquals(List.of(), catalog.types("ARC_CONDITION"), "a group the server did not send is empty");
    }

    @Test
    void specIsTheTypesFieldSchemas() {
        JsonObject kill = catalog.spec("OBJECTIVE", "kill");
        assertEquals(List.of("entity", "count"), List.copyOf(kill.keySet()));
        assertEquals("integer", kill.getAsJsonObject("count").get("type").getAsString());
        assertEquals(0, catalog.spec("REWARD", "xp").getAsJsonObject("amount").get("minimum").getAsInt());
    }

    @Test
    void specOfAnUnknownGroupOrTypeIsEmpty() {
        assertTrue(catalog.spec("OBJECTIVE", "missing").isEmpty());
        assertTrue(catalog.spec("QUEST", "item").isEmpty());
        assertTrue(catalog.spec(null, "item").isEmpty());
    }
}
