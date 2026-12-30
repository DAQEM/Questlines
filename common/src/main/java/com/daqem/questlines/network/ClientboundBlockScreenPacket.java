package com.daqem.questlines.network;

import com.daqem.questlines.Questlines;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.NotNull;

import java.util.Optional;

/**
 * Opens a screen for a world block: its configuration screen, or the quest book at the block's questline or quest.
 */
public record ClientboundBlockScreenPacket(Action action, BlockPos pos, Optional<Identifier> target) implements CustomPacketPayload {

    public enum Action { CONFIGURE, OPEN_QUESTLINE, OPEN_QUEST }

    public static final Type<@NotNull ClientboundBlockScreenPacket> TYPE = new Type<>(Questlines.API.getId("block_screen"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundBlockScreenPacket> STREAM_CODEC = StreamCodec.composite(
            NetworkCodecs.ofEnum(Action.class), ClientboundBlockScreenPacket::action,
            BlockPos.STREAM_CODEC, ClientboundBlockScreenPacket::pos,
            Identifier.STREAM_CODEC.apply(ByteBufCodecs::optional), ClientboundBlockScreenPacket::target,
            ClientboundBlockScreenPacket::new
    );

    @Override
    public @NotNull Type<? extends @NotNull CustomPacketPayload> type() {
        return TYPE;
    }
}
