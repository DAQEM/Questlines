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
 * Pins or unpins a quest on the player's tracker. Pins are saved with the player's progress.
 */
public record ServerboundPinPacket(Identifier quest, boolean pinned) implements CustomPacketPayload {

    public static final Type<@NotNull ServerboundPinPacket> TYPE = new Type<>(Questlines.API.getId("pin"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundPinPacket> STREAM_CODEC = StreamCodec.composite(
            Identifier.STREAM_CODEC, ServerboundPinPacket::quest,
            ByteBufCodecs.BOOL, ServerboundPinPacket::pinned,
            ServerboundPinPacket::new
    );

    @Override
    public @NotNull Type<? extends @NotNull CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ServerboundPinPacket packet, ServerboundContext context) {
        ServerPlayer player = context.player();
        QuestEngine.setPinned(player, packet.quest, packet.pinned);
    }
}
