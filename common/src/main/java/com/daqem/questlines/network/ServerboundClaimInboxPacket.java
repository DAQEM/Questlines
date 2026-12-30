package com.daqem.questlines.network;

import com.daqem.knot.networking.ServerboundContext;
import com.daqem.questlines.Questlines;
import com.daqem.questlines.engine.RewardInbox;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jetbrains.annotations.NotNull;

/**
 * Sent by the client when the player clicks the Reward Inbox button to collect overflow reward items.
 */
public record ServerboundClaimInboxPacket() implements CustomPacketPayload {

    public static final ServerboundClaimInboxPacket INSTANCE = new ServerboundClaimInboxPacket();
    public static final Type<@NotNull ServerboundClaimInboxPacket> TYPE = new Type<>(Questlines.API.getId("claim_inbox"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundClaimInboxPacket> STREAM_CODEC =
            StreamCodec.unit(INSTANCE);

    @Override
    public @NotNull Type<? extends @NotNull CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ServerboundClaimInboxPacket packet, ServerboundContext context) {
        RewardInbox.claim(context.player());
    }
}
