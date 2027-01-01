package com.daqem.questlines.book.parse;

import com.daqem.questlines.book.reward.RewardTable;
import com.daqem.questlines.book.reward.Reward;
import com.daqem.questlines.support.TestQuests;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityTypes;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CrateDropsParseTest {

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    @Test
    void defaultsToTheNoRewardCratesTag() {
        RewardTable.CrateDrops drops = RewardTableParser.parseCrateDrops(json("{\"chance\": 0.25}"));
        assertEquals(0.25F, drops.chance(), 1e-6);
        assertTrue(drops.only().isEmpty());
        assertEquals(List.of(RewardTable.CrateDrops.DEFAULT_EXCLUDE), drops.exclude().tags());
        assertTrue(drops.dropsFrom(EntityTypes.ZOMBIE));
    }

    @Test
    void onlyAndExcludeFilterMobs() {
        RewardTable.CrateDrops drops = RewardTableParser.parseCrateDrops(json(
                "{\"chance\": 1, \"only\": [\"minecraft:zombie\", \"minecraft:husk\", \"#minecraft:undead\"], \"exclude\": \"minecraft:husk\"}"));
        assertTrue(drops.dropsFrom(EntityTypes.ZOMBIE));
        assertFalse(drops.dropsFrom(EntityTypes.HUSK), "exclude wins over only");
        assertFalse(drops.dropsFrom(EntityTypes.COW), "not in only");
        assertEquals(1, drops.only().tags().size());
        assertTrue(drops.exclude().tags().isEmpty(), "a table's own exclude replaces the default tag");
    }

    @Test
    void rejectsBadChancesAndUnknownMobs() {
        assertThrows(JsonParseException.class, () -> RewardTableParser.parseCrateDrops(json("{\"chance\": 0}")));
        assertThrows(JsonParseException.class, () -> RewardTableParser.parseCrateDrops(json("{\"chance\": 1.5}")));
        assertThrows(JsonParseException.class, () -> RewardTableParser.parseCrateDrops(json(
                "{\"chance\": 0.5, \"exclude\": [\"minecraft:not_a_mob\"]}")));
    }

    @Test
    void rollIndexPicksAWeightedEntry() {
        Reward common = new TestQuests.TestReward();
        Reward rare = new TestQuests.TestReward();
        RewardTable table = new RewardTable(Identifier.fromNamespaceAndPath("test", "crate"), Component.literal("Crate"),
                null, false, List.of(new RewardTable.Entry(common, 9), new RewardTable.Entry(rare, 1)));
        RandomSource random = RandomSource.create(7L);
        int rareHits = 0;
        for (int i = 0; i < 1000; i++) {
            int index = table.rollIndex(random);
            assertTrue(index == 0 || index == 1);
            if (index == 1) {
                rareHits++;
            }
        }
        assertTrue(rareHits > 50 && rareHits < 160, "about a tenth of the rolls are rare, got " + rareHits);
        RewardTable empty = new RewardTable(Identifier.fromNamespaceAndPath("test", "empty"), Component.literal("Empty"),
                null, false, List.of());
        assertEquals(-1, empty.rollIndex(random));
    }
}
