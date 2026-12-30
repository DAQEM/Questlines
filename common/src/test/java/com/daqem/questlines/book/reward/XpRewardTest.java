package com.daqem.questlines.book.reward;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class XpRewardTest {

    @Test
    void showsItsAmountOnAnXpBottle() {
        XpReward reward = new XpReward(null, null, 250, false);
        assertEquals("questlines:xp", reward.type().toString());
        assertEquals(250, reward.displayCount());
        assertSame(Items.EXPERIENCE_BOTTLE, reward.displayIcon().item().value());
        assertNull(reward.receivedItem(), "XP is not an item");
        assertEquals(5, new XpReward(null, null, 5, true).displayCount(), "levels show their count too");
    }

    @Test
    void titleIconAndScope() {
        ItemStackTemplate icon = new ItemStackTemplate(Items.EMERALD);
        XpReward reward = new XpReward(Component.literal("Wisdom"), icon, 10, true);
        assertEquals("Wisdom", reward.displayText().getString());
        assertSame(icon, reward.displayIcon());
        assertEquals(RewardScope.MEMBER, reward.scope());
        RewardScope once = new RewardScope(RewardScope.Kind.ONCE, 0);
        assertSame(reward, reward.withScope(once));
        assertEquals(once, reward.scope());
    }
}
