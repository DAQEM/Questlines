package com.daqem.questlines.importer.ftb;

import com.daqem.questlines.importer.ImportReport;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FtbCratesTest {

    private static JsonObject addTo(FtbFixture fixture, String tableName) {
        FtbConversion conversion = fixture.assigned();
        FtbCrates crates = new FtbCrates(conversion, fixture.text(conversion));
        JsonObject table = new JsonObject();
        JsonObject nbt = conversion.pack().tables.stream().filter(f -> f.name().equals(tableName)).findFirst().orElseThrow().nbt();
        crates.addTo(table, nbt, "reward_table x", "pack:reward_tables/" + tableName);
        return table;
    }

    @Test
    void tablesWithoutACrateAreLeftAlone() {
        JsonObject table = addTo(new FtbFixture().data("{ drop_loot_crates: true }").table("t", "{ id: \"00000000000000D1\" }"), "t");
        assertTrue(table.isEmpty());
    }

    @Test
    void crateLookBecomesNameColorAndGlow() {
        JsonObject table = addTo(new FtbFixture().table("t", """
                { id: "00000000000000D1", loot_crate: { item_name: "&lRare Crate", color: 1193046, glow: true } }"""), "t");
        JsonObject crate = table.getAsJsonObject("crate");
        assertEquals("**Rare Crate**", crate.get("name").getAsString());
        assertEquals("#123456", crate.get("color").getAsString());
        assertTrue(crate.get("glow").getAsBoolean());
        assertFalse(table.has("crate_drops"), "drops need drop_loot_crates in data.snbt");
    }

    @Test
    void defaultLookIsLeftOut() {
        JsonObject table = addTo(new FtbFixture().table("t", """
                { id: "00000000000000D1", loot_crate: { item_name: "", color: 16777215, glow: false } }"""), "t");
        assertTrue(table.isEmpty());
    }

    @Test
    void dropChanceIsTheCratesShareOfMonsterDrops() {
        FtbFixture fixture = new FtbFixture().data("{ drop_loot_crates: true }")
                .table("common", "{ id: \"00000000000000D1\", loot_crate: { drops: { monster: 10, passive: 350, boss: 0 } } }")
                .table("rare", "{ id: \"00000000000000D2\", loot_crate: { drops: { monster: 30 } } }");
        JsonObject drops = addTo(fixture, "common").getAsJsonObject("crate_drops");
        // 10 of 600 (no drop) + 10 + 30.
        assertEquals(0.0156, drops.get("chance").getAsDouble());
        assertFalse(drops.has("only"));
        ImportReport.Entry entry = fixture.report.entries().stream().filter(e -> e.what().equals("loot_crate drops")).findFirst().orElseThrow();
        assertEquals(ImportReport.Severity.APPROXIMATED, entry.severity());
        assertEquals("Drop chance 1.56% from every mob; FTB Quests: monster 1.56%, passive 8.05%", entry.reason());
    }

    @Test
    void passiveChanceIsUsedWhenMonstersDoNotDropIt() {
        FtbFixture fixture = new FtbFixture().data("{ drop_loot_crates: true, loot_crate_no_drop: { passive: 100 } }")
                .table("t", "{ id: \"00000000000000D1\", loot_crate: { drops: { passive: 100 } } }");
        assertEquals(0.5, addTo(fixture, "t").getAsJsonObject("crate_drops").get("chance").getAsDouble());
    }

    @Test
    void bossOnlyCratesAreLimitedToBossesWithoutAReport() {
        FtbFixture fixture = new FtbFixture().data("{ drop_loot_crates: true }")
                .table("t", "{ id: \"00000000000000D1\", loot_crate: { drops: { boss: 5 } } }");
        JsonObject drops = addTo(fixture, "t").getAsJsonObject("crate_drops");
        assertEquals(1.0, drops.get("chance").getAsDouble());
        assertEquals("#c:bosses", drops.getAsJsonArray("only").get(0).getAsString());
        assertTrue(fixture.report.entries().isEmpty());
    }

    @Test
    void cratesThatNeverDropGetNoDrops() {
        FtbFixture fixture = new FtbFixture().data("{ drop_loot_crates: true }")
                .table("t", "{ id: \"00000000000000D1\", loot_crate: { drops: { monster: 0, passive: -3 } } }");
        assertFalse(addTo(fixture, "t").has("crate_drops"));
    }
}
