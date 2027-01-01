package com.daqem.questlines.network;

import com.daqem.knot.networking.ServerboundContext;
import com.daqem.questlines.Questlines;
import com.daqem.questlines.admin.AdminViews;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.NotNull;

import java.util.Optional;

/**
 * An action from the admin view: refresh or close it, complete or reset a quest, or switch the target's progress
 * lock of a quest ({@link Action#LOCK}), all its quests ({@link Action#LOCK_ALL}) or its rewards
 * ({@link Action#FREEZE_REWARDS}). The server checks the permission of every action.
 */
public record ServerboundAdminPacket(String target, Action action, Optional<Identifier> quest) implements CustomPacketPayload {

    public enum Action {
        REFRESH,
        CLOSE,
        COMPLETE,
        RESET,
        LOCK,
        LOCK_ALL,
        FREEZE_REWARDS
    }

    public static final Type<@NotNull ServerboundAdminPacket> TYPE = new Type<>(Questlines.API.getId("admin"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundAdminPacket> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, ServerboundAdminPacket::target,
            NetworkCodecs.ofEnum(Action.class), ServerboundAdminPacket::action,
            Identifier.STREAM_CODEC.apply(ByteBufCodecs::optional), ServerboundAdminPacket::quest,
            ServerboundAdminPacket::new
    );

    @Override
    public @NotNull Type<? extends @NotNull CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ServerboundAdminPacket packet, ServerboundContext context) {
        AdminViews.handle(context.player(), packet);
    }
}
