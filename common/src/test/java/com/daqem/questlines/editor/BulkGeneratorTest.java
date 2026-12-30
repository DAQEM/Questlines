package com.daqem.questlines.editor;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BulkGeneratorTest {

    private static final Identifier LINE = Identifier.parse("pack:metals");

    private static JsonObject files() {
        return JsonParser.parseString("""
                {"pack:metals/_questline": {"title": "Metals"},
                 "pack:metals/iron_ingot": {"title": "Iron", "position": [4, 1]},
                 "pack:metals/start": {"title": "Start", "position": [0, 3]}}
                """).getAsJsonObject();
    }

    private static List<BulkGenerator.Entry> entries(String... items) {
        List<BulkGenerator.Entry> list = new ArrayList<>();
        for (String item : items) {
            list.add(new BulkGenerator.Entry(item, "", 1));
        }
        return list;
    }

    @Test
    void rowLayoutIdsAndObjectives() {
        var options = new BulkGenerator.Options(BulkGenerator.ObjectiveType.SUBMIT_ITEM, 0, false, 10, 2, null, 0);
        JsonObject changes = BulkGenerator.generate(files(), LINE,
                List.of(new BulkGenerator.Entry("minecraft:iron_ingot", "Iron Ingot", 3),
                        new BulkGenerator.Entry("minecraft:gold_ingot", "Gold Ingot", 1)), options);
        // The existing iron_ingot quest keeps its id; the new one gets a suffix.
        assertTrue(changes.has("pack:metals/iron_ingot_2"));
        assertTrue(changes.has("pack:metals/gold_ingot"));
        assertFalse(changes.has("pack:metals/_questline"), "An existing questline is not rewritten");
        JsonObject iron = changes.getAsJsonObject("pack:metals/iron_ingot_2");
        assertEquals("Iron Ingot", iron.get("title").getAsString());
        assertEquals("minecraft:iron_ingot", iron.get("icon").getAsString());
        assertEquals("[10,2]", iron.get("position").toString());
        assertEquals("{\"type\":\"submit_item\",\"item\":\"minecraft:iron_ingot\",\"count\":3}",
                iron.getAsJsonArray("objectives").get(0).toString());
        assertEquals("[12,2]", changes.getAsJsonObject("pack:metals/gold_ingot").get("position").toString());
        assertFalse(changes.getAsJsonObject("pack:metals/gold_ingot").getAsJsonArray("objectives").get(0).getAsJsonObject().has("count"),
                "A count of 1 is the default and is not written");
        assertFalse(iron.has("requires"));
    }

    @Test
    void gridLayoutWrapsRows() {
        var options = new BulkGenerator.Options(BulkGenerator.ObjectiveType.HAVE_ITEM, 2, false, 0, 0, null, 0);
        assertArrayEquals(new double[]{0, 0}, BulkGenerator.position(options, 0));
        assertArrayEquals(new double[]{2, 0}, BulkGenerator.position(options, 1));
        assertArrayEquals(new double[]{0, 2}, BulkGenerator.position(options, 2));
        assertArrayEquals(new double[]{2, 4}, BulkGenerator.position(options, 5));
    }

    @Test
    void chainRequiresPreviousAndAnchor() {
        Identifier anchor = Identifier.parse("pack:metals/start");
        var options = new BulkGenerator.Options(BulkGenerator.ObjectiveType.CRAFT, 0, true, 2, 3, anchor, 4);
        JsonObject changes = BulkGenerator.generate(files(), LINE, entries("minecraft:oak_planks", "minecraft:stick"), options);
        assertEquals("start", changes.getAsJsonObject("pack:metals/oak_planks").get("requires").getAsString());
        assertEquals("oak_planks", changes.getAsJsonObject("pack:metals/stick").get("requires").getAsString());
        assertEquals(4, changes.getAsJsonObject("pack:metals/stick").getAsJsonArray("objectives").get(0).getAsJsonObject().get("count").getAsInt(),
                "A fixed count overrides the entry counts");
        assertEquals("craft", changes.getAsJsonObject("pack:metals/stick").getAsJsonArray("objectives").get(0).getAsJsonObject().get("type").getAsString());
    }

    @Test
    void newQuestlineGetsAFileAndDuplicatesMerge() {
        Identifier line = Identifier.parse("pack:new_line");
        var options = new BulkGenerator.Options(BulkGenerator.ObjectiveType.HAVE_ITEM, 0, false, 0, 0, null, 0);
        JsonObject changes = BulkGenerator.generate(files(), line,
                List.of(new BulkGenerator.Entry("minecraft:diamond", "", 2), new BulkGenerator.Entry("minecraft:diamond", "", 5),
                        new BulkGenerator.Entry("mod:gems/ruby", "", 1)), options);
        assertEquals("New Line", changes.getAsJsonObject("pack:new_line/_questline").get("title").getAsString());
        JsonObject diamond = changes.getAsJsonObject("pack:new_line/diamond");
        assertEquals(7, diamond.getAsJsonArray("objectives").get(0).getAsJsonObject().get("count").getAsInt());
        assertEquals("Diamond", diamond.get("title").getAsString(), "Missing titles come from the item id");
        assertTrue(changes.has("pack:new_line/ruby"));
        assertEquals(3, changes.size());
    }

    @Test
    void startsRightOfExistingQuestsAndCaps() {
        assertArrayEquals(new double[]{6, 1}, BulkGenerator.start(files(), LINE, null));
        assertArrayEquals(new double[]{2, 3}, BulkGenerator.start(files(), LINE, Identifier.parse("pack:metals/start")));
        assertArrayEquals(new double[]{0, 0}, BulkGenerator.start(files(), Identifier.parse("pack:empty"), null));
        List<BulkGenerator.Entry> many = new ArrayList<>();
        for (int i = 0; i < BulkGenerator.MAX_QUESTS + 20; i++) {
            many.add(new BulkGenerator.Entry("mod:item_" + i, "", 1));
        }
        assertEquals(BulkGenerator.MAX_QUESTS, BulkGenerator.merge(many).size());
    }
}
