package com.daqem.questlines.network.view;

import com.daqem.questlines.network.NetworkCodecs;
import com.daqem.questlines.progress.QuestState;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A player's progress on one quest, as sent to their client. {@code deadline} (a timed quest's end) and
 * {@code resetAt} (when a repeating quest starts over) are server epoch milliseconds, or 0. {@code leaderboard} lists
 * the top contributors of a team or server quest this round, plus the viewing player's own row if they are further
 * down; it is empty for personal quests.
 */
public record QuestProgressView(Identifier quest, QuestState state, Map<String, Integer> counts, boolean pinned,
                                long deadline, long resetAt, int completions, List<ContributorView> leaderboard) {

    /** Rows sent at most, besides the viewing player's own row. */
    public static final int LEADERBOARD_SIZE = 5;

    public QuestProgressView {
        leaderboard = List.copyOf(leaderboard);
    }

    public QuestProgressView(Identifier quest, QuestState state, Map<String, Integer> counts, boolean pinned) {
        this(quest, state, counts, pinned, 0L, 0L, 0, List.of());
    }

    public QuestProgressView(Identifier quest, QuestState state, Map<String, Integer> counts, boolean pinned,
                             long deadline, long resetAt, int completions) {
        this(quest, state, counts, pinned, deadline, resetAt, completions, List.of());
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, QuestProgressView> STREAM_CODEC = StreamCodec.composite(
            Identifier.STREAM_CODEC, QuestProgressView::quest,
            NetworkCodecs.ofEnum(QuestState.class), QuestProgressView::state,
            ByteBufCodecs.map(HashMap::new, ByteBufCodecs.STRING_UTF8, ByteBufCodecs.VAR_INT), QuestProgressView::counts,
            ByteBufCodecs.BOOL, QuestProgressView::pinned,
            ByteBufCodecs.VAR_LONG, QuestProgressView::deadline,
            ByteBufCodecs.VAR_LONG, QuestProgressView::resetAt,
            ByteBufCodecs.VAR_INT, QuestProgressView::completions,
            ContributorView.STREAM_CODEC.apply(ByteBufCodecs.list()), QuestProgressView::leaderboard,
            QuestProgressView::new
    );

    public int count(String objective) {
        return counts.getOrDefault(objective, 0);
    }
}
