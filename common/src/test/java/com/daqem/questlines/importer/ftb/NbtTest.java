package com.daqem.questlines.importer.ftb;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.daqem.questlines.importer.ftb.FtbFixture.snbt;
import static org.junit.jupiter.api.Assertions.*;

class NbtTest {

    @Test
    void strReadsPrimitivesAndIgnoresEverythingElse() {
        JsonObject nbt = snbt("{ name: \"Stone\", number: 3, list: [1], compound: {} }");
        assertEquals("Stone", Nbt.str(nbt, "name"));
        assertEquals("3", Nbt.str(nbt, "number"));
        assertEquals("", Nbt.str(nbt, "list"));
        assertEquals("", Nbt.str(nbt, "compound"));
        assertEquals("", Nbt.str(nbt, "missing"));
    }

    @Test
    void booleansMayBeBytesNumbersOrText() {
        JsonObject nbt = snbt("{ a: true, b: false, c: 1b, d: 0b, e: \"TRUE\", f: \"False\", g: \"maybe\", h: 2.5d, i: {} }");
        assertEquals(Boolean.TRUE, Nbt.tristate(nbt, "a"));
        assertEquals(Boolean.FALSE, Nbt.tristate(nbt, "b"));
        assertEquals(Boolean.TRUE, Nbt.tristate(nbt, "c"));
        assertEquals(Boolean.FALSE, Nbt.tristate(nbt, "d"));
        assertEquals(Boolean.TRUE, Nbt.tristate(nbt, "e"));
        assertEquals(Boolean.FALSE, Nbt.tristate(nbt, "f"));
        assertNull(Nbt.tristate(nbt, "g"));
        assertEquals(Boolean.TRUE, Nbt.tristate(nbt, "h"));
        assertNull(Nbt.tristate(nbt, "i"));
        assertNull(Nbt.tristate(nbt, "missing"), "a missing key is FTB's DEFAULT");

        assertTrue(Nbt.bool(nbt, "c"));
        assertFalse(Nbt.bool(nbt, "g"), "unreadable values count as false");
        assertFalse(Nbt.bool(nbt, "missing"));
    }

    @Test
    void numbersFallBackWhenMissingOrNotNumeric() {
        JsonObject nbt = snbt("{ d: 1.5d, f: 2.0f, l: 9000000000L, text: \"12\", word: \"twelve\", list: [] }");
        assertEquals(1.5, Nbt.dbl(nbt, "d", 0));
        assertEquals(2.0, Nbt.dbl(nbt, "f", 0));
        assertEquals(7.0, Nbt.dbl(nbt, "text", 7.0), "dbl only reads numbers");
        assertEquals(7.0, Nbt.dbl(nbt, "missing", 7.0));

        assertEquals(9_000_000_000L, Nbt.lng(nbt, "l", 0));
        assertEquals(12L, Nbt.lng(nbt, "text", 0), "lng parses numeric text");
        assertEquals(-1L, Nbt.lng(nbt, "word", -1));
        assertEquals(-1L, Nbt.lng(nbt, "list", -1));
        assertEquals(1L, Nbt.lng(nbt, "d", 0), "decimals are truncated");
    }

    @Test
    void integerClampsToTheIntRange() {
        JsonObject nbt = snbt("{ big: 9000000000L, small: -9000000000L, ok: 42 }");
        assertEquals(Integer.MAX_VALUE, Nbt.integer(nbt, "big", 0));
        assertEquals(Integer.MIN_VALUE, Nbt.integer(nbt, "small", 0));
        assertEquals(42, Nbt.integer(nbt, "ok", 0));
        assertEquals(5, Nbt.integer(nbt, "missing", 5));
    }

    @Test
    void compoundsAndStringListsSkipWrongTypes() {
        JsonObject nbt = snbt("{ c: { a: 1 }, notC: 3, list: [{ a: 1 }, 2, { b: 2 }], strings: [\"x\", 2, {}], single: \"one\" }");
        assertEquals(1, Nbt.compound(nbt, "c").get("a").getAsInt());
        assertTrue(Nbt.compound(nbt, "notC").isEmpty());
        assertTrue(Nbt.compound(nbt, "missing").isEmpty());

        List<JsonObject> compounds = Nbt.compounds(nbt, "list");
        assertEquals(2, compounds.size());
        assertEquals(2, compounds.get(1).get("b").getAsInt());
        assertTrue(Nbt.compounds(nbt, "c").isEmpty());

        assertEquals(List.of("x", "2"), Nbt.strings(nbt, "strings"));
        assertEquals(List.of("one"), Nbt.strings(nbt, "single"), "a single string is a list of one");
        assertEquals(List.of(), Nbt.strings(nbt, "missing"));
    }

    @Test
    void hexNormalizesIdsToSixteenUppercaseDigits() {
        assertEquals("0000000000001A2B", Nbt.hex("1a2b"));
        assertEquals("0000000000001A2B", Nbt.hex("#1A2B"));
        assertEquals("0000000000001A2B", Nbt.hex(" 1a2b "));
        assertEquals("FFFFFFFFFFFFFFFF", Nbt.hex("ffffffffffffffff"));
        assertEquals("4CF0000000000001", Nbt.hex(new JsonPrimitive(5543931141293080577L)), "numbers are ids too");
        assertEquals("FFFFFFFFFFFFFFFF", Nbt.hex(new JsonPrimitive(-1L)), "negative longs keep their bits");
    }

    @Test
    void hexRejectsZeroAndNonIds() {
        assertNull(Nbt.hex("0"));
        assertNull(Nbt.hex(new JsonPrimitive(0)));
        assertNull(Nbt.hex(""));
        assertNull(Nbt.hex("#"));
        assertNull(Nbt.hex("xyz"));
        assertNull(Nbt.hex("11111111111111111"), "more than 16 digits");
        assertNull(Nbt.hex((JsonElement) null));
        assertNull(Nbt.hex(new JsonArray()));
    }
}
