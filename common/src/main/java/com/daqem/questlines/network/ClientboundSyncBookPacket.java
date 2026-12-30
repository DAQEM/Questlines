package com.daqem.questlines.network;

import com.daqem.questlines.Questlines;
import com.daqem.questlines.network.view.BookView;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jetbrains.annotations.NotNull;

/**
 * Replaces the client's copy of the quest book with what the player may currently see.
 */
public record ClientboundSyncBookPacket(BookView book) implements CustomPacketPayload {

    public static final Type<@NotNull ClientboundSyncBookPacket> TYPE = new Type<>(Questlines.API.getId("sync_book"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundSyncBookPacket> STREAM_CODEC =
            BookView.STREAM_CODEC.map(ClientboundSyncBookPacket::new, ClientboundSyncBookPacket::book);

    @Override
    public @NotNull Type<? extends @NotNull CustomPacketPayload> type() {
        return TYPE;
    }
}
