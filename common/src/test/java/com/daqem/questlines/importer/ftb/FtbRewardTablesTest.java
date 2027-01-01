package com.daqem.questlines.importer.ftb;

import com.daqem.questlines.importer.ImportReport;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FtbRewardTablesTest {

    private static final String COMMON = """
            { id: "00000000000000D1", title: "Common Loot", icon: "minecraft:chest", hide_tooltip: true, loot_size: 3, rewards: [
              { id: "6B00000000000001", type: "item", item: "minecraft:diamond" }
              { id: "6B00000000000002", type: "xp", xp: 10, weight: 4.0f }
              { id: "6B00000000000003", type: "xp", xp: 20, weight: 0.0f }
            ] }""";

    private final FtbFixture fixture = new FtbFixture();

    private @Nullable JsonObject tableReward(FtbFixture.Parts parts, String snbt, List<JsonObject> expanded) {
        JsonObject nbt = FtbFixture.snbt(snbt);
        return parts.tables().tableReward(FtbSimpleRewards.rewardType(nbt), nbt, "reward 1", "pack:c/q", expanded);
    }

    private @Nullable JsonObject tableReward(FtbFixture.Parts parts, String snbt) {
        return tableReward(parts, snbt, new ArrayList<>());
    }

    @Test
    void isTableReward() {
        for (String type : List.of("choice", "random", "loot", "all_table")) {
            assertTrue(FtbRewardTables.isTableReward(type), type);
        }
        assertFalse(FtbRewardTables.isTableReward("item"));
    }

    @Test
    void writeProducesATableDocumentWithWeights() {
        FtbFixture.Parts parts = fixture.table("common", COMMON).parts();
        parts.tables().write(parts.index().tablesByHex.get("00000000000000D1"));
        JsonObject table = parts.document("reward_tables/common");
        assertEquals("Common Loot", table.get("title").getAsString());
        assertEquals("minecraft:chest", table.get("icon").getAsString());
        assertTrue(table.get("hide_preview").getAsBoolean());
        JsonArray rewards = table.getAsJsonArray("rewards");
        assertEquals(3, rewards.size());
        assertFalse(rewards.get(0).getAsJsonObject().has("weight"), "weight 1 is the default");
        assertEquals(4, rewards.get(1).getAsJsonObject().get("weight").getAsInt());
        assertFalse(rewards.get(2).getAsJsonObject().has("weight"));
        assertEquals("Weight 0 (always given) became weight 1", FtbFixture.reason(fixture.report, "weight"));
        assertEquals(1, parts.tables().converted());

        parts.tables().write(parts.index().tablesByHex.get("00000000000000D1"));
        assertEquals(1, parts.tables().converted(), "writing twice changes nothing");
    }

    @Test
    void tablesWithoutImportableRewardsAreNotWritten() {
        FtbFixture.Parts parts = fixture
                .table("empty", "{ id: \"00000000000000D1\", rewards: [{ type: \"ftbquests:pokemon\" }] }")
                .table("nested", "{ id: \"00000000000000D2\", rewards: [{ id: \"6B00000000000009\", type: \"random\", table_id: \"00000000000000D1\" }] }")
                .table("vanilla", "{ id: \"00000000000000D3\", loot_table_id: \"minecraft:chests/simple_dungeon\" }")
                .parts();
        parts.index().tablesByHex.values().forEach(parts.tables()::write);
        assertEquals(0, parts.tables().converted());
        assertTrue(parts.conversion().documents().isEmpty());
        assertTrue(FtbFixture.reported(fixture.report, ImportReport.Severity.UNMAPPED, "reward_table 00000000000000D1", "reward table"));
        assertEquals("Reward tables cannot contain table rewards", FtbFixture.reason(fixture.report, "reward random"));
        assertFalse(FtbFixture.reported(fixture.report, ImportReport.Severity.UNMAPPED, "reward_table 00000000000000D3", "reward table"),
                "a vanilla loot table needs no rewards");
    }

    @Test
    void referencedTablesAreWrittenFirstAndReferenced() {
        FtbFixture.Parts parts = fixture.table("common", COMMON).parts();
        assertEquals(FtbFixture.snbt("{ type: \"random\", rolls: 3, table: \"common\" }"),
                tableReward(parts, "{ type: \"random\", table_id: \"00000000000000D1\" }"));
        assertNotNull(parts.document("reward_tables/common"), "the table is written when first needed");
        assertEquals(FtbFixture.snbt("{ type: \"random\", table: \"common\" }"),
                tableReward(parts, "{ type: \"loot\", table_id: \"00000000000000D1\" }"), "loot rolls once");
        assertEquals(FtbFixture.snbt("{ type: \"choice\", table: \"common\" }"),
                tableReward(parts, "{ type: \"choice\", table_id: \"00000000000000D1\" }"));
        assertEquals(FtbFixture.snbt("{ type: \"table\", table: \"common\" }"),
                tableReward(parts, "{ type: \"all_table\", table_id: 209L }"), "numeric table ids work");
    }

    @Test
    void lootRewardsOfCrateTablesHandOutTheCrate() {
        FtbFixture.Parts parts = fixture.table("rare", """
                { id: "00000000000000D1", empty_weight: 5.0f, loot_crate: { string_id: "rare" }, rewards: [{ type: "xp" }] }""").parts();
        assertEquals(FtbFixture.snbt("{ type: \"crate\", table: \"rare\" }"),
                tableReward(parts, "{ type: \"loot\", table_id: \"00000000000000D1\" }"));
        assertEquals("Rolls always give a reward: the chance of nothing is not imported", FtbFixture.reason(fixture.report, "empty_weight"));
    }

    @Test
    void vanillaLootTablesBecomeLootTableRewards() {
        FtbFixture.Parts parts = fixture.table("vanilla", "{ id: \"00000000000000D1\", loot_table_id: \"minecraft:chests/x\", loot_size: 2 }").parts();
        assertEquals(FtbFixture.snbt("{ type: \"loot_table\", loot_table: \"minecraft:chests/x\", rolls: 2 }"),
                tableReward(parts, "{ type: \"random\", table_id: \"00000000000000D1\" }"));
    }

    @Test
    void missingOrBrokenTablesAreReported() {
        FtbFixture.Parts parts = fixture.table("broken", "{ id: \"00000000000000D1\", rewards: [] }").parts();
        assertNull(tableReward(parts, "{ type: \"random\", table_id: \"00000000000000FF\" }"));
        assertEquals("References a reward table that does not exist", FtbFixture.reason(fixture.report, "reward random"));
        assertNull(tableReward(parts, "{ type: \"choice\", table_id: \"00000000000000D1\" }"));
        assertEquals("Its reward table 00000000000000D1 could not be imported", FtbFixture.reason(fixture.report, "reward choice"));
    }

    @Test
    void inlineTablesBecomeInlineRewards() {
        FtbFixture.Parts parts = fixture.parts();
        String data = "table_data: { loot_size: 2, rewards: [{ type: \"xp\", xp: 1, weight: 2.0f }, { type: \"xp\", xp: 2 }] }";
        JsonObject random = tableReward(parts, "{ type: \"random\", " + data + " }");
        assertEquals("random", random.get("type").getAsString());
        assertEquals(2, random.get("rolls").getAsInt());
        assertEquals(2, random.getAsJsonArray("rewards").get(0).getAsJsonObject().get("weight").getAsInt());

        JsonObject choice = tableReward(parts, "{ type: \"choice\", " + data + " }");
        assertEquals("choice", choice.get("type").getAsString());
        assertFalse(choice.has("rolls"));
        assertFalse(choice.getAsJsonArray("rewards").get(0).getAsJsonObject().has("weight"), "choices have no weights");

        List<JsonObject> expanded = new ArrayList<>();
        assertNull(tableReward(parts, "{ type: \"all_table\", " + data + " }", expanded));
        assertEquals(List.of(FtbFixture.snbt("{ type: \"xp\", amount: 1 }"), FtbFixture.snbt("{ type: \"xp\", amount: 2 }")), expanded);

        assertNull(tableReward(parts, "{ type: \"random\", table_data: { rewards: [] } }"));
        assertEquals("Its inline reward table has no importable rewards", FtbFixture.reason(fixture.report, "reward random"));
    }

    @Test
    void crateItemsBecomeCrateRewardsOfTheirTable() {
        FtbFixture.Parts parts = fixture.table("rare", """
                { id: "00000000000000D1", loot_crate: { string_id: "rare" }, rewards: [{ type: "xp" }] }""").parts();
        JsonObject reward = parts.tables().crateReward(FtbFixture.snbt("""
                { item: { id: "ftbquests:lootcrate", count: 3, components: { "ftbquests:loot_crate": "rare" } } }"""), "reward 1", "t");
        assertEquals(FtbFixture.snbt("{ type: \"crate\", table: \"rare\", count: 3 }"), reward);
        assertEquals(1, parts.tables().converted());

        assertEquals(FtbFixture.snbt("{ type: \"crate\", table: \"rare\" }"), parts.tables().crateReward(FtbFixture.snbt("""
                { item: { id: "ftbquests:lootcrate", tag: { type: "d1" } } }"""), "reward 1", "t"), "a hex crate id finds the table");

        assertNull(parts.tables().crateReward(FtbFixture.snbt("{ item: { id: \"ftbquests:lootcrate\", tag: { type: \"epic\" } } }"), "reward 2", "t"));
        assertEquals("No reward table has the loot crate 'epic'", FtbFixture.reason(fixture.report, "reward loot crate"));
    }

    @Test
    void aCrateInsideItsOwnTableIsRefused() {
        FtbFixture.Parts parts = fixture.table("loop", """
                { id: "00000000000000D1", loot_crate: { string_id: "loop" }, rewards: [
                  { type: "xp" }
                  { id: "6B00000000000001", type: "item", item: { id: "ftbquests:lootcrate", components: { "ftbquests:loot_crate": "loop" } } }
                ] }""").parts();
        parts.tables().write(parts.index().tablesByHex.get("00000000000000D1"));
        assertEquals(1, parts.document("reward_tables/loop").getAsJsonArray("rewards").size());
        assertEquals("The crate of reward table 00000000000000D1 would contain itself, directly or through other crates",
                FtbFixture.reason(fixture.report, "reward loot crate"));
    }
}
