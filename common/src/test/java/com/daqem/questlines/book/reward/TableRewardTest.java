package com.daqem.questlines.book.reward;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TableRewardTest {

    @Test
    void describesItselfAsItsTable() {
        RewardTable table = RandomRewardTest.table(null, false);
        TableReward reward = new TableReward(null, null, table, false);
        assertEquals("questlines:table", reward.type().toString());
        assertSame(table, reward.table());
        assertEquals("Loot", reward.displayText().getString());
        assertEquals("All", new TableReward(Component.literal("All"), null, table, false).displayText().getString());
        assertEquals(1, reward.displayCount());
    }

    @Test
    void iconIsTheTablesOrABundle() {
        assertSame(Items.BUNDLE, new TableReward(null, null, RandomRewardTest.table(null, false), false).displayIcon().item().value());
        ItemStackTemplate gem = new ItemStackTemplate(Items.EMERALD);
        assertSame(gem, new TableReward(null, null, RandomRewardTest.table(gem, false), false).displayIcon());
    }

    @Test
    void hidingThePreviewComesFromTheRewardOrItsTable() {
        assertFalse(new TableReward(null, null, RandomRewardTest.table(null, false), false).hidePreview());
        assertTrue(new TableReward(null, null, RandomRewardTest.table(null, false), true).hidePreview());
        assertTrue(new TableReward(null, null, RandomRewardTest.table(null, true), false).hidePreview());
    }
}
