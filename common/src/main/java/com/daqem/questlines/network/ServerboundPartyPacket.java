package com.daqem.questlines.network;

import com.daqem.knot.networking.ServerboundContext;
import com.daqem.questlines.Questlines;
import com.daqem.questlines.team.PartyScreens;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.jetbrains.annotations.NotNull;

import java.util.Optional;
import java.util.UUID;

/** A party screen action; the server answers with a {@link ClientboundPartyPacket}. */
public record ServerboundPartyPacket(Action action, Optional<UUID> target) implements CustomPacketPayload {

    public enum Action { REFRESH, CREATE, INVITE, JOIN, DECLINE, LEAVE }

    public static final Type<@NotNull ServerboundPartyPacket> TYPE = new Type<>(Questlines.API.getId("party_action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundPartyPacket> STREAM_CODEC = StreamCodec.composite(
            NetworkCodecs.ofEnum(Action.class), ServerboundPartyPacket::action,
            UUIDUtil.STREAM_CODEC.apply(ByteBufCodecs::optional), ServerboundPartyPacket::target,
            ServerboundPartyPacket::new
    );

    public ServerboundPartyPacket(Action action) {
        this(action, Optional.empty());
    }

    @Override
    public @NotNull Type<? extends @NotNull CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ServerboundPartyPacket packet, ServerboundContext context) {
        PartyScreens.handle(context.player(), packet.action, packet.target.orElse(null));
    }
}
