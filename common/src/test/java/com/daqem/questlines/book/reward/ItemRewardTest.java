package com.daqem.questlines.book.reward;

import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ItemRewardTest {

    @Test
    void countIsAtLeastOne() {
        ItemStackTemplate bread = new ItemStackTemplate(Items.BREAD);
        assertEquals(1, new ItemReward(null, null, bread, 0).displayCount());
        assertEquals(1, new ItemReward(null, null, bread, -4).displayCount());
        assertEquals(100, new ItemReward(null, null, bread, 100).displayCount(), "more than a stack is fine");
        assertEquals("questlines:item", new ItemReward(null, null, bread, 1).type().toString());
    }

    @Test
    void iconAndReceivedItemAreOneOfTheItem() {
        ItemReward reward = new ItemReward(null, null, new ItemStackTemplate(Items.BREAD, 16), 3);
        assertSame(Items.BREAD, reward.displayIcon().item().value());
        assertEquals(1, reward.displayIcon().count());
        assertEquals(1, reward.receivedItem().count());
        assertSame(Items.BREAD, reward.receivedItem().item().value());

        ItemStackTemplate icon = new ItemStackTemplate(Items.CAKE);
        assertSame(icon, new ItemReward(null, icon, new ItemStackTemplate(Items.BREAD), 1).displayIcon());
    }
}
