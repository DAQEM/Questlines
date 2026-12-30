package com.daqem.questlines.importer.ftb;

import com.daqem.questlines.importer.ImportReport;
import com.daqem.questlines.importer.ImportValidator;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FtbRewardConverterTest {

    private static final Identifier QUEST = Identifier.fromNamespaceAndPath("pack", "c/q");

    private final FtbFixture fixture = new FtbFixture();

    private JsonObject addTo(String questNbt) {
        JsonObject quest = new JsonObject();
        fixture.parts().rewards().addTo(quest, FtbFixture.snbt(questNbt), QUEST, "quest 1");
        return quest;
    }

    @Test
    void claimModes() {
        assertEquals("auto", FtbRewardConverter.claimFor("enabled"));
        assertEquals("auto_silent", FtbRewardConverter.claimFor("no_toast"));
        assertEquals("auto_silent", FtbRewardConverter.claimFor("invisible"));
        assertEquals("manual", FtbRewardConverter.claimFor("disabled"));
        assertEquals("manual", FtbRewardConverter.claimFor("anything"));
    }

    @Test
    void rewardsAreConvertedCountedAndMapped() {
        JsonObject quest = addTo("""
                { rewards: [
                  { id: "6A00000000000001", type: "xp", xp: 5 }
                  { id: "6A00000000000002", type: "ftbquests:pokemon" }
                ] }""");
        JsonArray rewards = quest.getAsJsonArray("rewards");
        assertEquals(1, rewards.size());
        assertEquals(FtbFixture.snbt("{ type: \"xp\", amount: 5 }"), rewards.get(0));
        assertFalse(quest.has("claim"), "manual like the book");
        assertEquals(1, fixture.report.count("rewards"));
    }

    @Test
    void rewardIdsPointToTheirQuest() {
        FtbFixture.Parts parts = fixture.parts();
        parts.rewards().addTo(new JsonObject(), FtbFixture.snbt("{ rewards: [{ id: \"6A00000000000001\", type: \"xp\" }] }"), QUEST, "quest 1");
        assertEquals("pack:c/q", parts.conversion().ids().rewards.get("6A00000000000001"));
    }

    @Test
    void noRewardsMeansNoRewardsOrClaim() {
        JsonObject quest = addTo("{}");
        assertTrue(quest.isEmpty());
    }

    @Test
    void claimFollowsAutoclaimAndFallsBackToManualWhenMixed() {
        assertEquals("auto", addTo("{ rewards: [{ type: \"xp\", auto: \"enabled\" }, { type: \"xp\", auto: \"enabled\" }] }").get("claim").getAsString());
        JsonObject mixed = addTo("{ rewards: [{ type: \"xp\", auto: \"enabled\" }, { type: \"xp\", auto: \"no_toast\" }] }");
        assertFalse(mixed.has("claim"), "manual is the book default");
        assertEquals("Rewards mix automatic and manual claiming; all are claimed manually", FtbFixture.reason(fixture.report, "auto"));
    }

    @Test
    void claimEqualToTheFileDefaultIsLeftOut() {
        fixture.data("{ default_autoclaim_rewards: \"enabled\" }");
        assertFalse(addTo("{ rewards: [{ type: \"xp\" }, { type: \"xp\", auto: \"default\" }] }").has("claim"));
        assertEquals("manual", addTo("{ rewards: [{ type: \"xp\", auto: \"disabled\" }] }").get("claim").getAsString());
    }

    @Test
    void inlineAllTableRewardsExpandIntoSeveralRewards() {
        JsonObject quest = addTo("""
                { rewards: [{ id: "6A00000000000001", type: "all_table", table_data: { rewards: [{ type: "xp", xp: 1 }, { type: "xp", xp: 2 }] } }] }""");
        assertEquals(2, quest.getAsJsonArray("rewards").size());
        assertEquals(2, fixture.report.count("rewards"));
    }

    @Test
    void rewardTitlesAreKeptAndTranslatedUnderTheRewardIndex() {
        fixture.lang("en_us", "reward.6A00000000000002.title", "Bread")
                .lang("de_de", "reward.6A00000000000002.title", "Brot");
        FtbFixture.Parts parts = fixture.parts();
        JsonObject quest = new JsonObject();
        parts.rewards().addTo(quest, FtbFixture.snbt("""
                { rewards: [{ id: "6A00000000000001", type: "xp" }, { id: "6A00000000000002", type: "item", item: "minecraft:bread", icon: "minecraft:apple" }] }"""),
                QUEST, "quest 1");
        JsonObject bread = quest.getAsJsonArray("rewards").get(1).getAsJsonObject();
        assertEquals("Bread", bread.get("title").getAsString());
        assertEquals("minecraft:apple", bread.get("icon").getAsString());
        assertEquals("Brot", parts.text().lang().get("de_de").get("quest.pack.c.q.reward.1.title"));
    }

    @Test
    void rewardsTheValidatorRejectsAreDropped() {
        fixture.validator = new ImportValidator() {
            @Override
            public @Nullable String reward(JsonObject reward) {
                return reward.get("type").getAsString().equals("xp") ? "No XP here" : null;
            }
        };
        fixture.table("rare", "{ id: \"00000000000000D1\", loot_crate: { string_id: \"rare\" }, rewards: [{ type: \"toast\" }] }");
        JsonObject quest = addTo("""
                { rewards: [
                  { id: "6A00000000000001", type: "xp" }
                  { id: "6A00000000000002", type: "item", item: { id: "ftbquests:lootcrate", components: { "ftbquests:loot_crate": "rare" } } }
                ] }""");
        JsonArray rewards = quest.getAsJsonArray("rewards");
        assertEquals(1, rewards.size());
        assertEquals("crate", rewards.get(0).getAsJsonObject().get("type").getAsString(), "crates skip the one-quest check");
        assertTrue(FtbFixture.reported(fixture.report, ImportReport.Severity.UNMAPPED, "reward 6A00000000000001", "reward xp"));
        assertEquals("No XP here", FtbFixture.reason(fixture.report, "reward xp"));
    }
}
