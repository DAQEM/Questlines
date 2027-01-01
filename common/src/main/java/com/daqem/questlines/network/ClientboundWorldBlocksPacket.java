package com.daqem.questlines.network;

import com.daqem.questlines.Questlines;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * The player's world block state: which blocks the server disabled, whether the player may bypass Quest Barriers, and
 * the barrier requirements ({@code quest:<id>}, {@code stage:<name>}) the player meets. The client predicts barrier
 * collisions with it, so they agree with the server.
 */
public record ClientboundWorldBlocksPacket(int disabledMask, boolean bypass, List<String> passable) implements CustomPacketPayload {

    public static final Type<@NotNull ClientboundWorldBlocksPacket> TYPE = new Type<>(Questlines.API.getId("world_blocks"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundWorldBlocksPacket> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ClientboundWorldBlocksPacket::disabledMask,
            ByteBufCodecs.BOOL, ClientboundWorldBlocksPacket::bypass,
            ByteBufCodecs.stringUtf8(256).apply(ByteBufCodecs.list(4096)), ClientboundWorldBlocksPacket::passable,
            ClientboundWorldBlocksPacket::new
    );

    @Override
    public @NotNull Type<? extends @NotNull CustomPacketPayload> type() {
        return TYPE;
    }
}
