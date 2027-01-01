package com.daqem.questlines.network;

import com.daqem.questlines.Questlines;
import com.daqem.questlines.network.view.RewardView;
import com.daqem.questlines.network.view.ViewCodecs;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jetbrains.annotations.NotNull;

import java.util.List;

/**
 * Plays the Reward Crate opening screen. The reward is already granted; {@code rolled} is the index in {@code options}
 * the reel stops on.
 */
public record ClientboundCrateOpenPacket(Component title, List<RewardView.Option> options, int rolled) implements CustomPacketPayload {

    public static final Type<@NotNull ClientboundCrateOpenPacket> TYPE = new Type<>(Questlines.API.getId("crate_open"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundCrateOpenPacket> STREAM_CODEC = StreamCodec.composite(
            ViewCodecs.TEXT, ClientboundCrateOpenPacket::title,
            RewardView.Option.STREAM_CODEC.apply(ByteBufCodecs.list()), ClientboundCrateOpenPacket::options,
            ByteBufCodecs.VAR_INT, ClientboundCrateOpenPacket::rolled,
            ClientboundCrateOpenPacket::new
    );

    @Override
    public @NotNull Type<? extends @NotNull CustomPacketPayload> type() {
        return TYPE;
    }
}
