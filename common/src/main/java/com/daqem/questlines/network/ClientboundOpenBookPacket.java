package com.daqem.questlines.network;

import com.daqem.questlines.Questlines;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.NotNull;

import java.util.Optional;

/**
 * Opens the quest book on the client, optionally focused on a quest. Sent by {@code /questlines open}.
 */
public record ClientboundOpenBookPacket(Optional<Identifier> quest) implements CustomPacketPayload {

    public static final Type<@NotNull ClientboundOpenBookPacket> TYPE = new Type<>(Questlines.API.getId("open_book"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundOpenBookPacket> STREAM_CODEC =
            Identifier.STREAM_CODEC.apply(ByteBufCodecs::optional).map(ClientboundOpenBookPacket::new, ClientboundOpenBookPacket::quest).cast();

    @Override
    public @NotNull Type<? extends @NotNull CustomPacketPayload> type() {
        return TYPE;
    }
}
