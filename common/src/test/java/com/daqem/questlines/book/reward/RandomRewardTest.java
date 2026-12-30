package com.daqem.questlines.book.reward;

import com.daqem.questlines.support.TestQuests;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RandomRewardTest {

    static RewardTable table(@Nullable ItemStackTemplate icon, boolean hidePreview) {
        return new RewardTable(Identifier.parse("pack:loot"), Component.literal("Loot"), icon, hidePreview,
                List.of(new RewardTable.Entry(new TestQuests.TestReward(), 1), new RewardTable.Entry(new TestQuests.TestReward(), 3)));
    }

    @Test
    void rollsAreAtLeastOne() {
        RewardTable table = table(null, false);
        RandomReward reward = new RandomReward(null, null, table, 4, false);
        assertEquals("questlines:random", reward.type().toString());
        assertSame(table, reward.table());
        assertEquals(4, reward.rolls());
        assertEquals(4, reward.displayCount());
        assertEquals(1, new RandomReward(null, null, table, 0, false).rolls());
    }

    @Test
    void hidingThePreviewComesFromTheRewardOrItsTable() {
        assertFalse(new RandomReward(null, null, table(null, false), 1, false).hidePreview());
        assertTrue(new RandomReward(null, null, table(null, false), 1, true).hidePreview());
        assertTrue(new RandomReward(null, null, table(null, true), 1, false).hidePreview());
    }

    @Test
    void iconIsTheTablesOrAChest() {
        assertSame(Items.CHEST, new RandomReward(null, null, table(null, false), 1, false).displayIcon().item().value());
        ItemStackTemplate gem = new ItemStackTemplate(Items.EMERALD);
        assertSame(gem, new RandomReward(null, null, table(gem, false), 1, false).displayIcon());
        ItemStackTemplate own = new ItemStackTemplate(Items.DIAMOND);
        assertSame(own, new RandomReward(null, own, table(gem, false), 1, false).displayIcon());
    }
}
