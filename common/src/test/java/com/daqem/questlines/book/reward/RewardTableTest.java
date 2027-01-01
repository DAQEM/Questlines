package com.daqem.questlines.book.reward;

import com.daqem.questlines.support.TestQuests;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RewardTableTest {

    @Test
    void calculatesWeightsChancesAndRollsProportionally() {
        Reward common = new TestQuests.TestReward();
        Reward rare = new TestQuests.TestReward();
        RewardTable table = new RewardTable(
                Identifier.fromNamespaceAndPath("test", "loot"),
                Component.literal("Loot"),
                null,
                false,
                List.of(
                        new RewardTable.Entry(common, 3.0),
                        new RewardTable.Entry(rare, 1.0)
                )
        );
        assertEquals(4.0, table.totalWeight(), 1e-6);
        assertEquals(0.75F, table.chanceOf(table.entries().get(0)), 1e-6);
        assertEquals(0.25F, table.chanceOf(table.entries().get(1)), 1e-6);

        RandomSource random = RandomSource.create(42L);
        int commonHits = 0;
        int rareHits = 0;
        for (int i = 0; i < 400; i++) {
            Reward rolled = table.roll(random);
            assertNotNull(rolled);
            if (rolled == common) {
                commonHits++;
            } else if (rolled == rare) {
                rareHits++;
            }
        }
        assertTrue(commonHits > rareHits, "Expected weight 3 entry to roll more often than weight 1");
        assertTrue(rareHits > 0, "Expected rare entry to roll at least once in 400 trials");
    }

    @Test
    void rejectsNonPositiveWeights() {
        assertThrows(IllegalArgumentException.class, () -> new RewardTable.Entry(new TestQuests.TestReward(), 0));
        assertThrows(IllegalArgumentException.class, () -> new RewardTable.Entry(new TestQuests.TestReward(), -2));
    }
}
