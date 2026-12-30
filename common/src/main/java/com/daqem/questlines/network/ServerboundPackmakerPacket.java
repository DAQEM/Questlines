package com.daqem.questlines.network;

import com.daqem.knot.Knot;
import com.daqem.knot.networking.ServerboundContext;
import com.daqem.questlines.Questlines;
import com.daqem.questlines.editor.PackmakerServer;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.NotNull;

import java.util.Optional;

/**
 * A request of the packmaker tools: a playtest control, the stats for the editor overlay, or the items of a bulk
 * generation source. The server checks the permission of every request (see {@link PackmakerServer}) and answers with
 * a {@link ClientboundPackmakerPacket}.
 */
public record ServerboundPackmakerPacket(Request request) implements CustomPacketPayload {

    /** One packmaker request. */
    public sealed interface Request permits PlaytestControl, FetchStats, FetchItems {
        Kind kind();
    }

    /** What a playtest control does; see {@link com.daqem.questlines.engine.Playtest#control}. */
    public enum PlaytestOp {
        /** Starts playtesting on a copy of the player's progress. */
        START,
        /** Leaves playtest. */
        STOP,
        /** Resets all sandboxed progress. */
        RESET_ALL,
        /** Unlocks the quest. */
        UNLOCK,
        /** Completes the quest. */
        COMPLETE,
        /** Resets the quest. */
        RESET,
        /** Sets the progress of one objective of the quest. */
        PROGRESS
    }

    /**
     * A playtest control.
     *
     * @param quest     the quest of {@link PlaytestOp#UNLOCK}, {@link PlaytestOp#COMPLETE}, {@link PlaytestOp#RESET} and
     *                  {@link PlaytestOp#PROGRESS}
     * @param objective the objective of {@link PlaytestOp#PROGRESS}, else empty
     * @param value     the new count of {@link PlaytestOp#PROGRESS}
     */
    public record PlaytestControl(PlaytestOp op, Optional<Identifier> quest, String objective, int value) implements Request {
        static final StreamCodec<ByteBuf, PlaytestControl> STREAM_CODEC = StreamCodec.composite(
                NetworkCodecs.ofEnum(PlaytestOp.class), PlaytestControl::op,
                Identifier.STREAM_CODEC.apply(ByteBufCodecs::optional), PlaytestControl::quest,
                ByteBufCodecs.stringUtf8(256), PlaytestControl::objective,
                ByteBufCodecs.VAR_INT, PlaytestControl::value,
                PlaytestControl::new);

        /** {@link PlaytestOp#START}, {@link PlaytestOp#STOP} or {@link PlaytestOp#RESET_ALL}. */
        public static PlaytestControl of(PlaytestOp op) {
            return new PlaytestControl(op, Optional.empty(), "", 0);
        }

        /** {@link PlaytestOp#UNLOCK}, {@link PlaytestOp#COMPLETE} or {@link PlaytestOp#RESET} of a quest. */
        public static PlaytestControl of(PlaytestOp op, Identifier quest) {
            return new PlaytestControl(op, Optional.of(quest), "", 0);
        }

        /** Sets an objective's count. */
        public static PlaytestControl progress(Identifier quest, String objective, int value) {
            return new PlaytestControl(PlaytestOp.PROGRESS, Optional.of(quest), objective, value);
        }

        @Override
        public Kind kind() {
            return Kind.PLAYTEST;
        }
    }

    /** Asks for the quest stats of the editor overlay. */
    public record FetchStats() implements Request {
        static final StreamCodec<ByteBuf, FetchStats> STREAM_CODEC = StreamCodec.unit(new FetchStats());

        @Override
        public Kind kind() {
            return Kind.STATS;
        }
    }

    /** Where bulk generation takes its items from. */
    public enum ItemSource {
        /** An item tag, or a block tag when no item tag has the id. */
        TAG,
        /** The outputs of a recipe type, optionally only those in an item tag. */
        RECIPE,
        /** The container the player looks at. */
        CHEST
    }

    /**
     * Asks for the items of a bulk generation source.
     *
     * @param value  the tag of {@link ItemSource#TAG} or the recipe type of {@link ItemSource#RECIPE}
     * @param filter the output tag of {@link ItemSource#RECIPE}
     */
    public record FetchItems(ItemSource source, String value, String filter) implements Request {
        static final StreamCodec<ByteBuf, FetchItems> STREAM_CODEC = StreamCodec.composite(
                NetworkCodecs.ofEnum(ItemSource.class), FetchItems::source,
                ByteBufCodecs.stringUtf8(256), FetchItems::value,
                ByteBufCodecs.stringUtf8(256), FetchItems::filter,
                FetchItems::new);

        @Override
        public Kind kind() {
            return Kind.ITEMS;
        }
    }

    /** The wire id of each request type. */
    public enum Kind {
        PLAYTEST,
        STATS,
        ITEMS;

        /** Looked up on use, not stored: a record's codec may still be initializing when this enum is. */
        StreamCodec<ByteBuf, ? extends Request> codec() {
            return switch (this) {
                case PLAYTEST -> PlaytestControl.STREAM_CODEC;
                case STATS -> FetchStats.STREAM_CODEC;
                case ITEMS -> FetchItems.STREAM_CODEC;
            };
        }
    }

    public static final Type<@NotNull ServerboundPackmakerPacket> TYPE = new Type<>(Questlines.API.getId("packmaker_request"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ServerboundPackmakerPacket> STREAM_CODEC =
            NetworkCodecs.ofEnum(Kind.class).<Request>dispatch(Request::kind, Kind::codec)
                    .map(ServerboundPackmakerPacket::new, ServerboundPackmakerPacket::request).cast();

    public static void send(Request request) {
        Knot.NETWORKING.sendToServer(new ServerboundPackmakerPacket(request));
    }

    @Override
    public @NotNull Type<? extends @NotNull CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ServerboundPackmakerPacket packet, ServerboundContext context) {
        PackmakerServer.handle(context.player(), packet.request());
    }
}
