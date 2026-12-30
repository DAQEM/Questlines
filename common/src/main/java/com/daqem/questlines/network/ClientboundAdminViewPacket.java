package com.daqem.questlines.network;

import com.daqem.questlines.Questlines;
import com.daqem.questlines.network.view.BookView;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Optional;

/**
 * Shows an admin the quest book as another player or a team sees it, read-only. While the view is open the client
 * keeps the admin's own book aside; closing it asks the server for the admin's book again.
 */
public record ClientboundAdminViewPacket(State state, Optional<Identifier> focus, BookView book) implements CustomPacketPayload {

    /**
     * How the team of a viewed player was found. Offline players' teams come from stored data: the team their team
     * quests are linked to, checked against the team providers where they can answer for offline players.
     */
    public enum TeamStatus {
        /** No team: team quests use the player's own progress. */
        NONE,
        /** The team shown is the player's current team. */
        LINKED,
        /** The player's team changed while they were offline; the view shows the team their progress is still linked
         * to, and {@code teamDetail} names the new team their progress moves to when they log in. */
        MOVED,
        /** The view shows the team recorded at the player's last team check; {@code teamDetail} names the provider
         * that cannot check offline players. */
        LAST_KNOWN,
        /** The team is unknown: the provider in {@code teamDetail} cannot check offline players and no team was
         * recorded, so team quests show the player's own progress. */
        UNKNOWN;

        public static final StreamCodec<ByteBuf, TeamStatus> STREAM_CODEC =
                NetworkCodecs.ofEnum(TeamStatus.class);
    }

    /**
     * The viewed target: {@code player:<uuid>} or {@code team:<holder key>}, a display label, whether actions are
     * possible (an online player), the target's admin locks, and for players the team whose progress the view shows
     * ({@code team}, empty without one) with how it was found.
     */
    public record State(String target, String label, boolean online, List<Identifier> locked, boolean progressLocked,
                        boolean rewardsFrozen, String team, TeamStatus teamStatus, String teamDetail) {

        public static final StreamCodec<RegistryFriendlyByteBuf, State> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, State::target,
                ByteBufCodecs.STRING_UTF8, State::label,
                ByteBufCodecs.BOOL, State::online,
                Identifier.STREAM_CODEC.apply(ByteBufCodecs.list()), State::locked,
                ByteBufCodecs.BOOL, State::progressLocked,
                ByteBufCodecs.BOOL, State::rewardsFrozen,
                ByteBufCodecs.STRING_UTF8, State::team,
                TeamStatus.STREAM_CODEC, State::teamStatus,
                ByteBufCodecs.STRING_UTF8, State::teamDetail,
                State::new
        );

        public boolean isLocked(Identifier quest) {
            return progressLocked || locked.contains(quest);
        }
    }

    public static final Type<@NotNull ClientboundAdminViewPacket> TYPE = new Type<>(Questlines.API.getId("admin_view"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundAdminViewPacket> STREAM_CODEC = StreamCodec.composite(
            State.STREAM_CODEC, ClientboundAdminViewPacket::state,
            Identifier.STREAM_CODEC.apply(ByteBufCodecs::optional), ClientboundAdminViewPacket::focus,
            BookView.STREAM_CODEC, ClientboundAdminViewPacket::book,
            ClientboundAdminViewPacket::new
    );

    @Override
    public @NotNull Type<? extends @NotNull CustomPacketPayload> type() {
        return TYPE;
    }
}
