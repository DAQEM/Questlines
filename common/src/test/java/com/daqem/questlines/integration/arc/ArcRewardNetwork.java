package com.daqem.questlines.integration.arc;

import com.daqem.arc.api.reward.IReward;
import com.daqem.arc.api.reward.IRewardSerializer;
import com.daqem.questlines.support.TestBuffers;
import net.minecraft.network.RegistryFriendlyByteBuf;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Network round trips of Arc rewards: chance and priority first, then the reward's own fields. */
final class ArcRewardNetwork {

    private ArcRewardNetwork() {
    }

    static <T extends IReward> byte[] write(IRewardSerializer<T> serializer, T reward) {
        RegistryFriendlyByteBuf buf = TestBuffers.buffer();
        serializer.toNetwork(buf, reward);
        byte[] bytes = new byte[buf.readableBytes()];
        buf.readBytes(bytes);
        return bytes;
    }

    /**
     * Writes the reward, reads it back and checks that the copy writes the same bytes, so every field survived. Returns
     * the copy.
     */
    static <T extends IReward> T roundTrip(IRewardSerializer<T> serializer, T reward) {
        byte[] bytes = write(serializer, reward);
        RegistryFriendlyByteBuf buf = TestBuffers.buffer();
        buf.writeBytes(bytes);
        double chance = buf.readDouble();
        int priority = buf.readInt();
        T copy = serializer.fromNetwork(buf, chance, priority);
        assertEquals(0, buf.readableBytes(), "Reading left bytes unread");
        assertEquals(reward.getChance(), copy.getChance());
        assertEquals(reward.getPriority(), copy.getPriority());
        assertArrayEquals(bytes, write(serializer, copy));
        return copy;
    }
}
