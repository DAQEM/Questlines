package com.daqem.questlines.network;

import com.daqem.knot.networking.ServerboundContext;
import com.daqem.questlines.Questlines;
import com.daqem.questlines.block.WorldBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.Map;

/**
 * Setting changes for a world block from its configuration screen. The server checks the player's permission, distance
 * and the values before applying them.
 */
public record ServerboundConfigureBlockPacket(BlockPos pos, Map<String, String> changes) implements CustomPacketPayload {

    public static final Type<@NotNull ServerboundConfigureBlockPacket> TYPE = new Type<>(Questlines.API.getId("configure_block"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundConfigureBlockPacket> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, ServerboundConfigureBlockPacket::pos,
            ByteBufCodecs.map(HashMap::new, ByteBufCodecs.stringUtf8(64), ByteBufCodecs.stringUtf8(256), 16), ServerboundConfigureBlockPacket::changes,
            ServerboundConfigureBlockPacket::new
    );

    @Override
    public @NotNull Type<? extends @NotNull CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ServerboundConfigureBlockPacket packet, ServerboundContext context) {
        WorldBlocks.configure(context.player(), packet.pos, packet.changes);
    }
}
