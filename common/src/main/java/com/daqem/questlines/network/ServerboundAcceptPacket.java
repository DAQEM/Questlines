package com.daqem.questlines.network;

import com.daqem.knot.networking.ServerboundContext;
import com.daqem.questlines.Questlines;
import com.daqem.questlines.engine.QuestEngine;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.NotNull;

/**
 * Accepts an {@code AVAILABLE} quest ({@code accept: manual}), moving it to {@code ACTIVE}.
 */
public record ServerboundAcceptPacket(Identifier quest) implements CustomPacketPayload {

    public static final Type<@NotNull ServerboundAcceptPacket> TYPE = new Type<>(Questlines.API.getId("accept"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundAcceptPacket> STREAM_CODEC =
            Identifier.STREAM_CODEC.map(ServerboundAcceptPacket::new, ServerboundAcceptPacket::quest).cast();

    @Override
    public @NotNull Type<? extends @NotNull CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ServerboundAcceptPacket packet, ServerboundContext context) {
        QuestEngine.accept(context.player(), packet.quest);
    }
}
