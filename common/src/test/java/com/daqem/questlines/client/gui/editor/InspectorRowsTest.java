package com.daqem.questlines.client.gui.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The pure part of {@link InspectorRows}: the label and summary of a list entry. Its layout needs the client's font. */
class InspectorRowsTest {

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    @Test
    void summaryShowsTheFirstIdentifyingValue() {
        assertEquals(": minecraft:oak_log", InspectorRows.summary(json("{\"type\": \"item\", \"item\": \"minecraft:oak_log\", \"count\": 4}")));
        assertEquals(": minecraft:zombie", InspectorRows.summary(json("{\"type\": \"kill\", \"entity\": \"minecraft:zombie\"}")));
        assertEquals(": say hi", InspectorRows.summary(json("{\"type\": \"command\", \"command\": \"say hi\"}")));
        assertEquals(": 5", InspectorRows.summary(json("{\"quest\": 5}")), "numbers count as plain values");
    }

    @Test
    void summaryPrefersTheTitleThenTheListOrder() {
        assertEquals(": Chop", InspectorRows.summary(json("{\"item\": \"minecraft:oak_log\", \"title\": \"Chop\"}")));
        assertEquals(": minecraft:stone", InspectorRows.summary(json("{\"entity\": \"minecraft:pig\", \"block\": \"minecraft:stone\"}")));
    }

    @Test
    void summarySkipsValuesThatAreNotPlain() {
        assertEquals(": minecraft:stone", InspectorRows.summary(json("{\"title\": {\"text\": \"Fancy\"}, \"item\": \"minecraft:stone\"}")));
        assertEquals("", InspectorRows.summary(json("{\"items\": [\"a\", \"b\"]}")));
        assertEquals("", InspectorRows.summary(json("{\"type\": \"xp\", \"amount\": 10}")));
    }

    @Test
    void entryLabelNumbersTheEntryWithItsTypeAndSummary() {
        assertEquals("1. item: minecraft:oak_log", InspectorRows.entryLabel(0, "", json("{\"type\": \"item\", \"item\": \"minecraft:oak_log\"}")));
        assertEquals("3. ¬ arc:biome", InspectorRows.entryLabel(2, "¬ ", json("{\"type\": \"arc:biome\"}")));
        assertEquals("2. ?", InspectorRows.entryLabel(1, "", json("{}")), "an entry without a type");
    }

    @Test
    void entriesThatAreNotObjectsReadAsEmpty() {
        JsonArray list = JsonParser.parseString("[{\"type\": \"xp\"}, \"oops\"]").getAsJsonArray();
        assertEquals("xp", InspectorRows.typeOf(InspectorRows.entry(list, 0)));
        assertEquals(new JsonObject(), InspectorRows.entry(list, 1));
    }
}
