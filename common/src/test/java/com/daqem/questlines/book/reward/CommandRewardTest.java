package com.daqem.questlines.book.reward;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Running the command needs a server; these cover what the reward shows. */
class CommandRewardTest {

    @Test
    void showsACommandBlockAndNoItem() {
        CommandReward reward = new CommandReward(null, null, "/say {player}");
        assertEquals("questlines:command", reward.type().toString());
        assertSame(Items.COMMAND_BLOCK, reward.defaultIcon().item().value());
        assertSame(Items.COMMAND_BLOCK, reward.displayIcon().item().value());
        assertEquals(1, reward.displayCount());
        assertNull(reward.receivedItem());
    }

    @Test
    void aTitleReplacesTheDescription() {
        assertEquals("Mystery", new CommandReward(Component.literal("Mystery"), null, "give {player} diamond").displayText().getString());
    }
}
