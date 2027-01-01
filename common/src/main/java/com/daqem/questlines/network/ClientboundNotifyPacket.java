package com.daqem.questlines.network;

import com.daqem.questlines.Questlines;
import com.daqem.questlines.network.view.ViewCodecs;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStackTemplate;
import org.jetbrains.annotations.NotNull;

import java.util.Optional;

/**
 * Tells the client to show a notification (toast) about a quest or a custom toast reward.
 */
public record ClientboundNotifyPacket(
        Identifier quest,
        Kind kind,
        Component title,
        Optional<ItemStackTemplate> icon,
        Optional<Component> header
) implements CustomPacketPayload {

    public ClientboundNotifyPacket(Identifier quest, Kind kind, Component title, Optional<ItemStackTemplate> icon) {
        this(quest, kind, title, icon, Optional.empty());
    }

    public enum Kind {
        UNLOCKED,
        COMPLETED,
        CLAIMED,
        CUSTOM
    }

    public static final Type<@NotNull ClientboundNotifyPacket> TYPE = new Type<>(Questlines.API.getId("notify"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundNotifyPacket> STREAM_CODEC = StreamCodec.composite(
            Identifier.STREAM_CODEC, ClientboundNotifyPacket::quest,
            NetworkCodecs.ofEnum(Kind.class), ClientboundNotifyPacket::kind,
            ViewCodecs.TEXT, ClientboundNotifyPacket::title,
            ViewCodecs.ICON, ClientboundNotifyPacket::icon,
            ViewCodecs.TEXT.apply(ByteBufCodecs::optional), ClientboundNotifyPacket::header,
            ClientboundNotifyPacket::new
    );

    @Override
    public @NotNull Type<? extends @NotNull CustomPacketPayload> type() {
        return TYPE;
    }
}
