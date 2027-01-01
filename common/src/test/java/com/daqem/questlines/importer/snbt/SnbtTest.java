package com.daqem.questlines.importer.snbt;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SnbtTest {

    @Test
    void readsFtbStyleCompoundsWithNewlineSeparators() {
        JsonObject root = Snbt.parse("""
                {
                	id: "1D0C3A5B7E9F2041"
                	"quoted key": 'single'
                	x: -2.5d
                	count: 4L
                	flag: 1b
                	small: 3s
                	ratio: 0.5f
                	enabled: true
                	tags: ["a", "b"]
                	empty: [ ]
                	nested: { a: 1, b: { c: false } }
                }
                """);
        assertEquals("1D0C3A5B7E9F2041", root.get("id").getAsString());
        assertEquals("single", root.get("quoted key").getAsString());
        assertEquals(-2.5, root.get("x").getAsDouble());
        assertEquals(Long.class, root.get("count").getAsNumber().getClass());
        assertEquals(4L, root.get("count").getAsLong());
        assertEquals(Byte.class, root.get("flag").getAsNumber().getClass());
        assertEquals(Short.class, root.get("small").getAsNumber().getClass());
        assertEquals(Float.class, root.get("ratio").getAsNumber().getClass());
        assertTrue(root.get("enabled").getAsBoolean());
        assertEquals(2, root.getAsJsonArray("tags").size());
        assertTrue(root.getAsJsonArray("empty").isEmpty());
        assertFalse(root.getAsJsonObject("nested").getAsJsonObject("b").get("c").getAsBoolean());
    }

    @Test
    void readsTypedArraysEscapesAndComments() {
        JsonObject root = Snbt.parse("""
                // a comment line
                {
                	position: [I; 10, 60, -5]
                	longs: [L; 1L, 2L]
                	bytes: [B; 1b, 0b]
                	text: "line \\"one\\"\\nline two \\\\ end"
                	# another comment
                	colon: "minecraft:stone"
                }
                """);
        JsonArray position = root.getAsJsonArray("position");
        assertEquals(3, position.size());
        assertEquals(-5, position.get(2).getAsInt());
        assertEquals(2, root.getAsJsonArray("longs").size());
        assertEquals(2, root.getAsJsonArray("bytes").size());
        assertEquals("line \"one\"\nline two \\ end", root.get("text").getAsString());
        assertEquals("minecraft:stone", root.get("colon").getAsString());
    }

    @Test
    void bareWordsThatAreNotNumbersStayStrings() {
        JsonObject root = Snbt.parse("{a: stone_block, b: 12abc, c: 1e3, d: -7}");
        assertEquals("stone_block", root.get("a").getAsString());
        assertEquals("12abc", root.get("b").getAsString());
        assertEquals(-7, root.get("d").getAsInt());
    }

    @Test
    void reportsErrorsWithTheirLine() {
        Snbt.SnbtException error = assertThrows(Snbt.SnbtException.class, () -> Snbt.parse("{\n a: 1\n b: [1, 2\n}"));
        assertTrue(error.getMessage().contains("line"), error.getMessage());
        assertThrows(Snbt.SnbtException.class, () -> Snbt.parse("[1, 2]"));
        assertThrows(Snbt.SnbtException.class, () -> Snbt.parse("{a: \"unterminated}"));
    }

    @Test
    void parsesSingleValues() {
        assertEquals(3L, Snbt.parseValue("3L").getAsLong());
        assertEquals("x", Snbt.parseValue("\"x\"").getAsString());
        assertEquals("minecraft:stone", Snbt.parseValue("{id: \"minecraft:stone\"}").getAsJsonObject().get("id").getAsString());
    }
}
