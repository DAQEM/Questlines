package com.daqem.questlines.network;

import com.daqem.questlines.Questlines;
import com.daqem.questlines.network.view.QuestProgressView;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Progress changes for quests the client already knows about.
 */
public record ClientboundProgressPacket(List<QuestProgressView> progress) implements CustomPacketPayload {

    public static final Type<@NotNull ClientboundProgressPacket> TYPE = new Type<>(Questlines.API.getId("progress"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundProgressPacket> STREAM_CODEC =
            QuestProgressView.STREAM_CODEC.apply(ByteBufCodecs.list()).map(ClientboundProgressPacket::new, ClientboundProgressPacket::progress);

    @Override
    public @NotNull Type<? extends @NotNull CustomPacketPayload> type() {
        return TYPE;
    }
}
