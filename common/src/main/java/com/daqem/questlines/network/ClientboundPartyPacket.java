package com.daqem.questlines.network;

import com.daqem.questlines.Questlines;
import com.daqem.questlines.network.view.PartyView;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jetbrains.annotations.NotNull;

/** The party screen's contents, sent after a {@link ServerboundPartyPacket}. With {@code open} the client opens it. */
public record ClientboundPartyPacket(PartyView view, boolean open) implements CustomPacketPayload {

    public static final Type<@NotNull ClientboundPartyPacket> TYPE = new Type<>(Questlines.API.getId("party"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundPartyPacket> STREAM_CODEC = StreamCodec.composite(
            PartyView.STREAM_CODEC, ClientboundPartyPacket::view,
            ByteBufCodecs.BOOL, ClientboundPartyPacket::open,
            ClientboundPartyPacket::new
    );

    @Override
    public @NotNull Type<? extends @NotNull CustomPacketPayload> type() {
        return TYPE;
    }
}
