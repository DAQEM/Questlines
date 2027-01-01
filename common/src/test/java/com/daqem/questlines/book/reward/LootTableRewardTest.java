package com.daqem.questlines.book.reward;

import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LootTableRewardTest {

    private static final Identifier TABLE = Identifier.parse("minecraft:chests/simple_dungeon");

    @Test
    void rollsAreAtLeastOneAndShownAsTheCount() {
        LootTableReward reward = new LootTableReward(null, null, TABLE, 3);
        assertEquals("questlines:loot_table", reward.type().toString());
        assertEquals(TABLE, reward.lootTable());
        assertEquals(3, reward.rolls());
        assertEquals(3, reward.displayCount());
        assertEquals(1, new LootTableReward(null, null, TABLE, 0).rolls());
        assertEquals(1, new LootTableReward(null, null, TABLE, -2).displayCount());
    }

    @Test
    void showsAChest() {
        assertSame(Items.CHEST, new LootTableReward(null, null, TABLE, 1).displayIcon().item().value());
        assertNull(new LootTableReward(null, null, TABLE, 1).receivedItem());
    }
}
