package com.daqem.questlines.network;

import com.daqem.questlines.Questlines;
import com.daqem.questlines.progress.QuestStats;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.NotNull;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** The server's answer to a {@link ServerboundPackmakerPacket}, or a playtest state change. */
public record ClientboundPackmakerPacket(Response response) implements CustomPacketPayload {

    /** One packmaker response. */
    public sealed interface Response permits PlaytestState, Stats, Items, Failed {
        Kind kind();
    }

    /** Whether the player playtests. */
    public record PlaytestState(boolean active) implements Response {
        static final StreamCodec<ByteBuf, PlaytestState> STREAM_CODEC = ByteBufCodecs.BOOL.map(PlaytestState::new, PlaytestState::active);

        @Override
        public Kind kind() {
            return Kind.PLAYTEST;
        }
    }

    /**
     * The stats of one quest for the editor overlay.
     *
     * @param rate   the share of players who unlocked the quest that completed it
     * @param median the median play time from unlock to completion in ticks, or -1 without samples
     */
    public record QuestStat(int unlocked, int completed, int completions, double rate, double median, int samples) {
        static final StreamCodec<ByteBuf, QuestStat> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, QuestStat::unlocked,
                ByteBufCodecs.VAR_INT, QuestStat::completed,
                ByteBufCodecs.VAR_INT, QuestStat::completions,
                ByteBufCodecs.DOUBLE, QuestStat::rate,
                ByteBufCodecs.DOUBLE, QuestStat::median,
                ByteBufCodecs.VAR_INT, QuestStat::samples,
                QuestStat::new);

        public static QuestStat of(QuestStats.Entry entry) {
            return new QuestStat(entry.unlocked(), entry.completed(), entry.completions(), entry.completionRate(), entry.median(),
                    entry.durations().size());
        }
    }

    /** The stats of every quest, and whether the server collects them. */
    public record Stats(boolean enabled, Map<Identifier, QuestStat> quests) implements Response {
        private static final StreamCodec<ByteBuf, Map<Identifier, QuestStat>> QUESTS =
                ByteBufCodecs.map(HashMap::new, Identifier.STREAM_CODEC, QuestStat.STREAM_CODEC);
        static final StreamCodec<ByteBuf, Stats> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL, Stats::enabled,
                QUESTS, Stats::quests,
                Stats::new);

        public static Stats of(boolean enabled, QuestStats stats) {
            Map<Identifier, QuestStat> quests = new HashMap<>();
            stats.quests().forEach((id, entry) -> quests.put(id, QuestStat.of(entry)));
            return new Stats(enabled, quests);
        }

        @Override
        public Kind kind() {
            return Kind.STATS;
        }
    }

    /** An item of a bulk generation source and how many of it there are. */
    public record ItemCount(Identifier item, int count) {
        static final StreamCodec<ByteBuf, ItemCount> STREAM_CODEC = StreamCodec.composite(
                Identifier.STREAM_CODEC, ItemCount::item,
                ByteBufCodecs.VAR_INT, ItemCount::count,
                ItemCount::new);
    }

    /**
     * The items of a bulk generation source.
     *
     * @param error a translation key when the source could not be read or has no items
     */
    public record Items(List<ItemCount> items, Optional<String> error) implements Response {
        static final StreamCodec<ByteBuf, Items> STREAM_CODEC = StreamCodec.composite(
                ItemCount.STREAM_CODEC.apply(ByteBufCodecs.list()), Items::items,
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs::optional), Items::error,
                Items::new);

        @Override
        public Kind kind() {
            return Kind.ITEMS;
        }
    }

    /** A request failed; {@code key} is a translation key. */
    public record Failed(String key) implements Response {
        static final StreamCodec<ByteBuf, Failed> STREAM_CODEC = ByteBufCodecs.stringUtf8(256).map(Failed::new, Failed::key);

        @Override
        public Kind kind() {
            return Kind.FAILED;
        }
    }

    /** The wire id of each response type. */
    public enum Kind {
        PLAYTEST,
        STATS,
        ITEMS,
        FAILED;

        /** Looked up on use, not stored: a record's codec may still be initializing when this enum is. */
        StreamCodec<ByteBuf, ? extends Response> codec() {
            return switch (this) {
                case PLAYTEST -> PlaytestState.STREAM_CODEC;
                case STATS -> Stats.STREAM_CODEC;
                case ITEMS -> Items.STREAM_CODEC;
                case FAILED -> Failed.STREAM_CODEC;
            };
        }
    }

    public static final Type<@NotNull ClientboundPackmakerPacket> TYPE = new Type<>(Questlines.API.getId("packmaker_response"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ClientboundPackmakerPacket> STREAM_CODEC =
            NetworkCodecs.ofEnum(Kind.class).<Response>dispatch(Response::kind, Kind::codec)
                    .map(ClientboundPackmakerPacket::new, ClientboundPackmakerPacket::response).cast();

    @Override
    public @NotNull Type<? extends @NotNull CustomPacketPayload> type() {
        return TYPE;
    }
}
