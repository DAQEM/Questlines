package com.daqem.questlines.network;

import com.daqem.knot.networking.ServerboundContext;
import com.daqem.questlines.Questlines;
import com.daqem.questlines.engine.QuestRewards;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Claims the rewards of one quest (with optional per-reward choice indices), or of every non-choice completed quest
 * when {@code quest} is empty.
 */
public record ServerboundClaimPacket(Optional<Identifier> quest, Map<Integer, Integer> choices) implements CustomPacketPayload {

    public static final Type<@NotNull ServerboundClaimPacket> TYPE = new Type<>(Questlines.API.getId("claim"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundClaimPacket> STREAM_CODEC = StreamCodec.composite(
            Identifier.STREAM_CODEC.apply(ByteBufCodecs::optional), ServerboundClaimPacket::quest,
            ByteBufCodecs.map(HashMap::new, ByteBufCodecs.VAR_INT, ByteBufCodecs.VAR_INT), ServerboundClaimPacket::choices,
            ServerboundClaimPacket::new
    );

    public ServerboundClaimPacket(Optional<Identifier> quest) {
        this(quest, Map.of());
    }

    @Override
    public @NotNull Type<? extends @NotNull CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ServerboundClaimPacket packet, ServerboundContext context) {
        ServerPlayer player = context.player();
        packet.quest.ifPresentOrElse(
                quest -> QuestRewards.claim(player, quest, packet.choices),
                () -> QuestRewards.claimAll(player));
    }
}
