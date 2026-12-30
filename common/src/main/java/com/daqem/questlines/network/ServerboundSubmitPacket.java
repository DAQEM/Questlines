package com.daqem.questlines.network;

import com.daqem.knot.networking.ServerboundContext;
import com.daqem.questlines.Questlines;
import com.daqem.questlines.engine.QuestEngine;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.NotNull;

/**
 * Advances a manual objective: hands in items for {@code submit_item} or ticks a {@code checkmark}.
 */
public record ServerboundSubmitPacket(Identifier quest, String objective) implements CustomPacketPayload {

    public static final Type<@NotNull ServerboundSubmitPacket> TYPE = new Type<>(Questlines.API.getId("submit"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundSubmitPacket> STREAM_CODEC = StreamCodec.composite(
            Identifier.STREAM_CODEC, ServerboundSubmitPacket::quest,
            ByteBufCodecs.STRING_UTF8, ServerboundSubmitPacket::objective,
            ServerboundSubmitPacket::new
    );

    @Override
    public @NotNull Type<? extends @NotNull CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ServerboundSubmitPacket packet, ServerboundContext context) {
        ServerPlayer player = context.player();
        QuestEngine.submit(player, packet.quest, packet.objective);
    }
}
