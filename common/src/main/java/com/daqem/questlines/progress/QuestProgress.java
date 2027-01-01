package com.daqem.questlines.progress;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

/**
 * Saved progress of one quest for one player. Objective counts are keyed by objective id so reordering objectives in
 * a quest file does not shift progress.
 */
public class QuestProgress {

    public static final Codec<QuestProgress> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("objectives", Map.of()).forGetter(progress -> progress.counts),
            Codec.LONG.optionalFieldOf("completed_at", 0L).forGetter(progress -> progress.completedAt),
            Codec.BOOL.optionalFieldOf("claimed", false).forGetter(progress -> progress.claimed),
            Codec.BOOL.optionalFieldOf("accepted", false).forGetter(progress -> progress.accepted),
            Codec.INT.optionalFieldOf("completions", 0).forGetter(progress -> progress.completions),
            Codec.LONG.optionalFieldOf("started_at", 0L).forGetter(progress -> progress.startedAt),
            Codec.LONG.optionalFieldOf("failed_at", 0L).forGetter(progress -> progress.failedAt),
            Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.INT).optionalFieldOf("contributions", Map.of()).forGetter(progress -> progress.contributions),
            Codec.INT.listOf().optionalFieldOf("granted_once", List.of()).forGetter(progress -> List.copyOf(progress.grantedOnce))
    ).apply(instance, QuestProgress::new));

    /** One player's share of a team or server quest's progress this round. */
    public record Contribution(UUID player, int amount) {
    }

    private final Map<String, Integer> counts;
    private long completedAt;
    private boolean claimed;
    private boolean accepted;
    private int completions;
    private long startedAt;
    private long failedAt;
    private final Map<UUID, Integer> contributions;
    private final TreeSet<Integer> grantedOnce;

    public QuestProgress() {
        // PlayerQuestData.get creates one of these for every quest without a record, often in loops over the whole
        // book: skip the copying constructor.
        this.counts = new HashMap<>();
        this.contributions = new HashMap<>();
        this.grantedOnce = new TreeSet<>();
    }

    private QuestProgress(Map<String, Integer> counts, long completedAt, boolean claimed, boolean accepted,
                          int completions, long startedAt, long failedAt, Map<UUID, Integer> contributions,
                          List<Integer> grantedOnce) {
        this.counts = new HashMap<>(counts);
        this.completedAt = completedAt;
        this.claimed = claimed;
        this.accepted = accepted;
        this.completions = completions;
        this.startedAt = startedAt;
        this.failedAt = failedAt;
        this.contributions = new HashMap<>(contributions);
        this.grantedOnce = new TreeSet<>(grantedOnce);
    }

    /** A copy of this record that shares no state with it. */
    public QuestProgress copy() {
        return new QuestProgress(counts(), completedAt(), isClaimed(), isAccepted(), completions(), startedAt(),
                failedAt(), contributions(), List.copyOf(grantedOnce()));
    }

    /** How much each player added to a team or server quest this round, by player. Empty for personal quests. */
    public Map<UUID, Integer> contributions() {
        return contributions;
    }

    public int contribution(UUID player) {
        return contributions().getOrDefault(player, 0);
    }

    public void addContribution(UUID player, int amount) {
        if (amount > 0) {
            contributions().merge(player, amount, Integer::sum);
        }
    }

    /** Contributors from most to least; ties keep a stable order by player id. */
    public List<Contribution> leaderboard() {
        List<Contribution> list = new ArrayList<>();
        contributions().forEach((player, amount) -> {
            if (amount > 0) {
                list.add(new Contribution(player, amount));
            }
        });
        list.sort(Comparator.comparingInt(Contribution::amount).reversed().thenComparing(Contribution::player));
        return list;
    }

    /** The player's place on the {@link #leaderboard()}, from 1, or 0 when they did not contribute. */
    public int rank(UUID player) {
        List<Contribution> board = leaderboard();
        for (int i = 0; i < board.size(); i++) {
            if (board.get(i).player().equals(player)) {
                return i + 1;
            }
        }
        return 0;
    }

    /** Indexes of {@code reward_scope: once} rewards that a member already received this round. */
    public Set<Integer> grantedOnce() {
        return grantedOnce;
    }

    /** How often the quest was completed, counting every round of a repeating quest. */
    public int completions() {
        return completions;
    }

    public void setCompletions(int completions) {
        this.completions = Math.max(0, completions);
    }

    /** When a timed quest became active, or 0. */
    public long startedAt() {
        return startedAt;
    }

    public void setStartedAt(long startedAt) {
        this.startedAt = startedAt;
    }

    public boolean isFailed() {
        return failedAt > 0;
    }

    public long failedAt() {
        return failedAt;
    }

    public void setFailedAt(long failedAt) {
        this.failedAt = failedAt;
    }

    /** Starts a repeating quest over: clears this round's progress and keeps the completion count. */
    public void restart() {
        counts.clear();
        completedAt = 0;
        claimed = false;
        accepted = false;
        startedAt = 0;
        failedAt = 0;
        contributions.clear();
        grantedOnce.clear();
    }

    public int count(String objective) {
        return counts.getOrDefault(objective, 0);
    }

    public void setCount(String objective, int count) {
        if (count <= 0) {
            counts.remove(objective);
        } else {
            counts.put(objective, count);
        }
    }

    public Map<String, Integer> counts() {
        return counts;
    }

    public boolean isCompleted() {
        return completedAt > 0;
    }

    /** True once the quest has been accepted, has any objective progress, or has been completed. */
    public boolean isStarted() {
        return isCompleted() || accepted || !counts.isEmpty() || completions > 0;
    }

    public boolean isAccepted() {
        return accepted;
    }

    public void setAccepted(boolean accepted) {
        this.accepted = accepted;
    }

    public long completedAt() {
        return completedAt;
    }

    public void setCompletedAt(long completedAt) {
        this.completedAt = completedAt;
    }

    public boolean isClaimed() {
        return claimed;
    }

    public void setClaimed(boolean claimed) {
        this.claimed = claimed;
    }

    public boolean isEmpty() {
        return counts.isEmpty() && completedAt == 0 && !claimed && !accepted && completions == 0 && startedAt == 0 && failedAt == 0
                && contributions.isEmpty() && grantedOnce.isEmpty();
    }

    /** Merges older progress (e.g. from a renamed alias) into this record, keeping the highest progress. */
    public void mergeFrom(QuestProgress other) {
        other.counts.forEach((obj, count) -> {
            if (count > counts.getOrDefault(obj, 0)) {
                counts.put(obj, count);
            }
        });
        if (other.completedAt > 0 && (this.completedAt == 0 || other.completedAt < this.completedAt)) {
            this.completedAt = other.completedAt;
        }
        this.claimed |= other.claimed;
        this.accepted |= other.accepted;
        this.completions = Math.max(this.completions, other.completions);
        other.contributions().forEach((player, amount) -> contributions().merge(player, amount, Math::max));
        grantedOnce().addAll(other.grantedOnce());
    }
}
