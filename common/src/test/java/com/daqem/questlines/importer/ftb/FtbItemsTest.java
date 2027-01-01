package com.daqem.questlines.importer.ftb;

import com.daqem.questlines.importer.ImportReport;
import com.daqem.questlines.importer.ImportValidator;
import com.daqem.questlines.importer.snbt.Snbt;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FtbItemsTest {

    private static FtbItems.ItemStack stack(String snbt) {
        return FtbItems.stack(Snbt.parseValue(snbt));
    }

    @Test
    void plainItemsAndStringIds() {
        assertEquals(new FtbItems.ItemStack("minecraft:stone", 1, null, false, null), FtbItems.stack(new JsonPrimitive("minecraft:stone")));
        assertEquals(new FtbItems.ItemStack("minecraft:stone", 3, null, false, null), stack("{ id: \"minecraft:stone\", count: 3 }"));
        assertEquals(3, stack("{ id: \"minecraft:stone\", Count: 3b }").count(), "pre-1.20.5 Count");
        assertEquals(1, stack("{ id: \"minecraft:stone\", count: 0 }").count(), "counts are at least 1");
        FtbItems.ItemStack legacy = stack("{ id: \"minecraft:stone\", tag: { Damage: 1 } }");
        assertTrue(legacy.legacyTag());
        FtbItems.ItemStack components = stack("{ id: \"minecraft:stone\", components: { \"minecraft:rarity\": \"rare\" } }");
        assertEquals("rare", components.components().get("minecraft:rarity").getAsString());
    }

    @Test
    void missingItemsAreErrors() {
        assertEquals("No item", FtbItems.stack(null).error());
        assertEquals("No item", FtbItems.stack(new JsonPrimitive("")).error());
        assertEquals("No item", stack("{ id: \"minecraft:air\" }").error());
        assertEquals("No item", stack("{ count: 2 }").error());
        assertEquals("Unreadable item []", FtbItems.stack(new JsonArray()).error());
    }

    @Test
    void filtersOfOneItemOrTagBecomeThatItemOrTag() {
        assertEquals("#c:ingots", stack("{ id: \"ftbfiltersystem:smart_filter\", count: 2, components: { \"ftbfiltersystem:filter\": \"item_tag(c:ingots)\" } }").id());
        assertEquals(2, stack("{ id: \"ftbfiltersystem:smart_filter\", count: 2, components: { \"ftbfiltersystem:filter\": \"item_tag(c:ingots)\" } }").count());
        assertEquals("minecraft:apple", stack("{ id: \"ftbfiltersystem:smart_filter\", components: { \"ftbfiltersystem:filter\": \"item(minecraft:apple)\" } }").id());
        assertEquals("#minecraft:logs", stack("{ id: \"itemfilters:tag\", tag: { value: \"minecraft:logs\" } }").id());
    }

    @Test
    void otherFiltersCannotBeImported() {
        assertEquals("Smart filter 'or(item(a:b),item(c:d))' is not a single item or tag",
                stack("{ id: \"ftbfiltersystem:smart_filter\", components: { \"ftbfiltersystem:filter\": \"or(item(a:b),item(c:d))\" } }").error());
        assertEquals("Smart filter '' is not a single item or tag", stack("{ id: \"ftbfiltersystem:smart_filter\" }").error());
        assertEquals("Item filter without a tag", stack("{ id: \"itemfilters:tag\" }").error());
        assertEquals("Item filter itemfilters:or cannot be imported", stack("{ id: \"itemfilters:or\" }").error());
    }

    @Test
    void jsonIsAPlainIdUnlessCountOrComponentsMatter() {
        FtbItems.ItemStack three = new FtbItems.ItemStack("minecraft:stone", 3, null, false, null);
        assertEquals(new JsonPrimitive("minecraft:stone"), FtbItems.json(three, false));
        JsonObject counted = FtbItems.json(three, true).getAsJsonObject();
        assertEquals("minecraft:stone", counted.get("id").getAsString());
        assertEquals(3, counted.get("count").getAsInt());
        assertFalse(counted.has("components"));

        JsonObject components = new JsonObject();
        components.addProperty("minecraft:rarity", "rare");
        JsonObject withComponents = FtbItems.json(new FtbItems.ItemStack("minecraft:stone", 1, components, false, null), true).getAsJsonObject();
        assertFalse(withComponents.has("count"), "a count of 1 is left out");
        assertEquals(components, withComponents.get("components"));
        assertEquals(new JsonPrimitive("minecraft:stone"),
                FtbItems.json(new FtbItems.ItemStack("minecraft:stone", 1, new JsonObject(), false, null), true), "empty components are left out");
    }

    @Test
    void stackIdsAndLootCrates() {
        assertEquals("minecraft:water", FtbItems.stackId(new JsonPrimitive("minecraft:water")));
        assertEquals("minecraft:lava", FtbItems.stackId(Snbt.parseValue("{ id: \"minecraft:lava\" }")));
        assertEquals("", FtbItems.stackId(null));
        assertEquals("", FtbItems.stackId(new JsonArray()));

        JsonElement modern = Snbt.parseValue("{ id: \"ftbquests:lootcrate\", components: { \"ftbquests:loot_crate\": \"rare\" } }");
        JsonElement legacy = Snbt.parseValue("{ id: \"ftbquests:lootcrate\", tag: { type: \"common\" } }");
        assertTrue(FtbItems.isCrate(modern));
        assertTrue(FtbItems.isCrate(new JsonPrimitive("ftbquests:lootcrate")));
        assertFalse(FtbItems.isCrate(new JsonPrimitive("minecraft:chest")));
        assertEquals("rare", FtbItems.crateId(modern));
        assertEquals("common", FtbItems.crateId(legacy));
        assertEquals("", FtbItems.crateId(new JsonPrimitive("ftbquests:lootcrate")));
    }

    @Test
    void iconsAreValidatedAndReported() {
        ImportReport report = new ImportReport("test");
        FtbItems items = new FtbItems(ImportValidator.ACCEPT_ALL, report);
        assertNull(items.icon(Snbt.parse("{}"), "s", "t"), "no icon, no report");
        assertTrue(report.entries().isEmpty());

        assertEquals(new JsonPrimitive("minecraft:stone"), items.icon(Snbt.parse("{ icon: \"minecraft:stone\" }"), "s", "t"));
        assertNull(items.icon(Snbt.parse("{ icon: { id: \"itemfilters:tag\", tag: { value: \"minecraft:logs\" } } }"), "s", "t"));
        assertEquals("Tag icons are not supported", FtbFixture.reason(report, "icon"));

        assertEquals(new JsonPrimitive("minecraft:stone"), items.icon(Snbt.parse("{ icon: { id: \"minecraft:stone\", tag: {} } }"), "s", "t"));
        assertTrue(report.entries().stream().anyMatch(e -> e.reason().equals("Pre-1.20.5 item NBT dropped")));
    }

    @Test
    void iconsDropUnknownComponentsBeforeGivingUp() {
        ImportReport report = new ImportReport("test");
        ImportValidator noComponents = new ImportValidator() {
            @Override
            public @Nullable String item(JsonElement item) {
                if (item.isJsonObject()) {
                    return "Unknown component";
                }
                return item.getAsString().equals("mod:missing") ? "Unknown item mod:missing" : null;
            }
        };
        FtbItems items = new FtbItems(noComponents, report);
        JsonElement icon = items.icon(Snbt.parse("{ icon: { id: \"minecraft:stone\", components: { \"mod:x\": 1 } } }"), "s", "t");
        assertEquals(new JsonPrimitive("minecraft:stone"), icon);
        assertEquals(ImportReport.Severity.APPROXIMATED, report.entries().getFirst().severity());
        assertEquals("Item components dropped: Unknown component", report.entries().getFirst().reason());

        assertNull(items.icon(Snbt.parse("{ icon: \"mod:missing\" }"), "s", "t"));
        ImportReport.Entry missing = report.entries().getLast();
        assertEquals(ImportReport.Severity.UNMAPPED, missing.severity());
        assertEquals("Unknown item mod:missing", missing.reason());
    }
}
