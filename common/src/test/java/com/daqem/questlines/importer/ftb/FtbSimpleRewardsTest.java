package com.daqem.questlines.importer.ftb;

import com.daqem.questlines.importer.ImportReport;
import com.google.gson.JsonObject;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FtbSimpleRewardsTest {

    private final FtbFixture fixture = new FtbFixture();

    private FtbSimpleRewards rewards() {
        FtbConversion conversion = fixture.assigned();
        return new FtbSimpleRewards(conversion, new FtbItems(conversion.validator(), conversion.report()));
    }

    private @Nullable JsonObject reward(String snbt) {
        JsonObject nbt = FtbFixture.snbt(snbt);
        return rewards().reward(FtbSimpleRewards.rewardType(nbt), nbt, "reward 1", "pack:c/q");
    }

    @Test
    void rewardTypeDropsThePrefixAndCratesAreItemRewards() {
        assertEquals("xp", FtbSimpleRewards.rewardType(FtbFixture.snbt("{ type: \"ftbquests:xp\" }")));
        assertEquals("item", FtbSimpleRewards.rewardType(FtbFixture.snbt("{ type: \"item\" }")));
        assertEquals("", FtbSimpleRewards.rewardType(FtbFixture.snbt("{}")));
        assertTrue(FtbSimpleRewards.isCrateReward("item", FtbFixture.snbt("{ item: \"ftbquests:lootcrate\" }")));
        assertFalse(FtbSimpleRewards.isCrateReward("xp", FtbFixture.snbt("{ item: \"ftbquests:lootcrate\" }")));
        assertFalse(FtbSimpleRewards.isCrateReward("item", FtbFixture.snbt("{ item: \"minecraft:chest\" }")));
    }

    @Test
    void itemRewards() {
        JsonObject reward = reward("{ type: \"item\", item: { id: \"minecraft:bread\", count: 1 }, count: 2 }");
        assertEquals(FtbFixture.snbt("{ type: \"item\", item: \"minecraft:bread\", count: 2 }"), reward);
        assertEquals(5, reward("{ type: \"item\", item: { id: \"minecraft:bread\", count: 5 } }").get("count").getAsInt(),
                "without a reward count the stack count is used");
        assertTrue(fixture.report.entries().isEmpty());
    }

    @Test
    void itemRewardLossesAreReported() {
        assertNotNull(reward("{ type: \"item\", item: { id: \"minecraft:bread\", tag: {} }, random_bonus: 3, only_one: true }"));
        assertEquals("Random bonus of up to 3 items dropped", FtbFixture.reason(fixture.report, "random_bonus"));
        assertEquals("Given to every claiming player, not only one", FtbFixture.reason(fixture.report, "only_one"));
        assertEquals("Pre-1.20.5 item NBT dropped", FtbFixture.reason(fixture.report, "item"));

        assertNull(reward("{ type: \"item\", item: { id: \"itemfilters:tag\", tag: { value: \"minecraft:logs\" } } }"));
        assertEquals("A tag is not an item", FtbFixture.reason(fixture.report, "reward item"));
    }

    @Test
    void xpRewardsUseFtbDefaults() {
        assertEquals(FtbFixture.snbt("{ type: \"xp\", amount: 100 }"), reward("{ type: \"xp\" }"));
        assertEquals(FtbFixture.snbt("{ type: \"xp\", amount: 7 }"), reward("{ type: \"xp\", xp: 7 }"));
        assertEquals(FtbFixture.snbt("{ type: \"xp\", amount: 1, levels: true }"), reward("{ type: \"xp_levels\" }"));
        assertEquals(FtbFixture.snbt("{ type: \"xp\", amount: 5, levels: true }"), reward("{ type: \"xp_levels\", xp_levels: 5 }"));
    }

    @Test
    void commandPlaceholdersAreTranslated() {
        JsonObject reward = reward("{ type: \"command\", command: \"/say {p} at {x} {y} {z}\" }");
        assertEquals("say {player} at ~ ~ ~", reward.get("command").getAsString());
        assertEquals("Command rewards run with server permissions", FtbFixture.reason(fixture.report, "permission_level"));
    }

    @Test
    void commandProblemsAreReported() {
        assertNotNull(reward("{ type: \"command\", command: \"say {team}\", feedback_message: \"hi\", elevate_perms: true }"));
        assertEquals("Placeholder {team} has no Questlines counterpart and is left as is", FtbFixture.reason(fixture.report, "command"));
        assertEquals("Command feedback messages are not shown", FtbFixture.reason(fixture.report, "feedback_message"));
        assertFalse(fixture.report.entries().stream().anyMatch(e -> e.what().equals("permission_level")), "elevated commands need no note");

        assertNull(reward("{ type: \"command\", command: \" / \" }"));
        assertEquals("Empty command", FtbFixture.reason(fixture.report, "reward command"));
    }

    @Test
    void advancementAndToastRewards() {
        assertEquals(FtbFixture.snbt("{ type: \"advancement\", advancement: \"minecraft:story/root\" }"),
                reward("{ type: \"advancement\", advancement: \"minecraft:story/root\" }"));
        assertEquals("c", reward("{ type: \"advancement\", advancement: \"a:b\", criterion: \"c\" }").get("criterion").getAsString());
        assertEquals("**Well done**", reward("{ type: \"toast\", description: \"&lWell done\" }").get("message").getAsString());
        assertEquals(FtbFixture.snbt("{ type: \"toast\" }"), reward("{ type: \"toast\" }"));
    }

    @Test
    void stageRewardsAreLowercasedAndValidated() {
        assertEquals(FtbFixture.snbt("{ type: \"stage\", stage: \"nether\", remove: true }"),
                reward("{ type: \"gamestage\", stage: \"nether\", remove: true }"));
        assertEquals("boss_done", reward("{ type: \"gamestage\", stage: \"Boss_Done\" }").get("stage").getAsString());
        assertEquals("Stage 'Boss_Done' renamed to 'boss_done'", FtbFixture.reason(fixture.report, "stage"));
        assertNull(reward("{ type: \"gamestage\", stage: \"has space\" }"));
        assertEquals("Stage name 'has space' is not a valid Questlines stage", FtbFixture.reason(fixture.report, "reward gamestage"));
    }

    @Test
    void customAndUnknownRewards() {
        JsonObject custom = reward("{ type: \"custom\", id: \"6A00000000000001\" }");
        assertEquals("custom", custom.get("type").getAsString());
        assertEquals("6A00000000000001", custom.getAsJsonObject("data").get("ftbquests_id").getAsString());
        assertTrue(FtbFixture.reported(fixture.report, ImportReport.Severity.INFO, "reward 1", "reward custom"));

        assertNull(reward("{ type: \"ftbquests:pokemon\" }"));
        assertEquals("Reward type has no Questlines counterpart", FtbFixture.reason(fixture.report, "reward ftbquests:pokemon"));
    }

    @Test
    void decorateAddsIconsAndReportsTeamRewards() {
        FtbSimpleRewards rewards = rewards();
        JsonObject converted = new JsonObject();
        rewards.decorate(converted, FtbFixture.snbt("{ icon: \"minecraft:apple\", team_reward: true }"), "reward 1", "pack:c/q");
        assertEquals("minecraft:apple", converted.get("icon").getAsString());
        assertEquals("Given to each player who claims it, not once per team", FtbFixture.reason(fixture.report, "team_reward"));
    }

    @Test
    void teamRewardsAreNotReportedAgainWhenTheFileSaysSo() {
        fixture.data("{ default_reward_team: true }");
        JsonObject converted = new JsonObject();
        rewards().decorate(converted, FtbFixture.snbt("{ team_reward: true }"), "reward 1", "pack:c/q");
        assertTrue(converted.isEmpty());
        assertTrue(fixture.report.entries().isEmpty());
    }
}
