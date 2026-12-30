package com.daqem.questlines.network;

import com.daqem.questlines.Questlines;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jetbrains.annotations.NotNull;

/**
 * Opens the shared UILib HUD editor for the pinned quests tracker on the client. Sent by {@code /questlines hud}.
 */
public record ClientboundOpenHudEditorPacket() implements CustomPacketPayload {

    public static final ClientboundOpenHudEditorPacket INSTANCE = new ClientboundOpenHudEditorPacket();
    public static final Type<@NotNull ClientboundOpenHudEditorPacket> TYPE = new Type<>(Questlines.API.getId("open_hud_editor"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundOpenHudEditorPacket> STREAM_CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public @NotNull Type<? extends @NotNull CustomPacketPayload> type() {
        return TYPE;
    }
}
