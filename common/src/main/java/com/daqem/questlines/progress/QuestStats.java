package com.daqem.questlines.progress;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Per-quest completion statistics for the editor's stats overlay (FEATURES.md §7.5), kept in world data and only ever
 * sent to editors.
 *
 * <p>For each quest: how many players reached it ({@code unlocked}), how many completed it at least once
 * ({@code completed}), every completion including repeats ({@code completions}), and the most recent
 * {@link #MAX_SAMPLES} unlock-to-complete durations in ticks of play time, so time spent offline does not count.
 * While a player has a quest unlocked but not completed, the play time at which it unlocked is kept in
 * {@code pending}; that entry is removed when they complete it, so pending stays small (each player's current
 * frontier) and is capped at {@link #MAX_PENDING} quests per player.</p>
 *
 * <p>Every player counts at most once per quest in {@code unlocked} and {@code completed}. When an admin resets a quest
 * a player had completed, the quest goes into that player's {@code resets} (also capped at {@link #MAX_PENDING}): the
 * unlock that follows is not counted again, and the next completion counts in {@code completions} like a repeat but
 * not as another completed player and without a time sample, so the rate and median describe each player's first run.
 * The marker is removed by that completion.</p>
 */
public final class QuestStats {

    /** Durations kept per quest; older samples are dropped first. */
    public static final int MAX_SAMPLES = 256;
    /** Unlocked, not yet completed quests remembered per player. */
    public static final int MAX_PENDING = 512;

    /** The statistics of one quest. */
    public static final class Entry {
        public static final Codec<Entry> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.INT.optionalFieldOf("unlocked", 0).forGetter(e -> e.unlocked),
                Codec.INT.optionalFieldOf("completed", 0).forGetter(e -> e.completed),
                Codec.INT.optionalFieldOf("completions", 0).forGetter(e -> e.completions),
                Codec.INT.listOf().optionalFieldOf("durations", List.of()).forGetter(e -> List.copyOf(e.durations))
        ).apply(instance, Entry::new));

        private int unlocked;
        private int completed;
        private int completions;
        private final List<Integer> durations;

        public Entry() {
            this(0, 0, 0, List.of());
        }

        private Entry(int unlocked, int completed, int completions, List<Integer> durations) {
            this.unlocked = unlocked;
            this.completed = completed;
            this.completions = completions;
            this.durations = new ArrayList<>(durations);
        }

        public int unlocked() {
            return unlocked;
        }

        public int completed() {
            return completed;
        }

        public int completions() {
            return completions;
        }

        public List<Integer> durations() {
            return List.copyOf(durations);
        }

        /** Completed players per player who reached the quest, from 0 to 1; 0 when nobody reached it. */
        public double completionRate() {
            return unlocked <= 0 ? 0 : Math.min(1.0, (double) completed / unlocked);
        }

        /** Median unlock-to-complete time in ticks of play time, or -1 without samples. */
        public double median() {
            return QuestStats.median(durations);
        }

        void addDuration(int ticks) {
            durations.add(Math.max(0, ticks));
            while (durations.size() > MAX_SAMPLES) {
                durations.removeFirst();
            }
        }

        void mergeFrom(Entry other) {
            unlocked += other.unlocked;
            completed += other.completed;
            completions += other.completions;
            other.durations.forEach(this::addDuration);
        }

        boolean isEmpty() {
            return unlocked == 0 && completed == 0 && completions == 0 && durations.isEmpty();
        }
    }

    public static final Codec<QuestStats> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.unboundedMap(Identifier.CODEC, Entry.CODEC).optionalFieldOf("quests", Map.of()).forGetter(s -> s.quests),
            Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.unboundedMap(Identifier.CODEC, Codec.INT))
                    .optionalFieldOf("pending", Map.of()).forGetter(s -> s.pending),
            Codec.unboundedMap(UUIDUtil.STRING_CODEC, Identifier.CODEC.listOf())
                    .optionalFieldOf("resets", Map.of()).forGetter(QuestStats::resetsForCodec)
    ).apply(instance, QuestStats::new));

    private final Map<Identifier, Entry> quests;
    private final Map<UUID, Map<Identifier, Integer>> pending;
    /** Quests reset by an admin after the player completed them, so the player is already counted. */
    private final Map<UUID, Set<Identifier>> resets;

    public QuestStats() {
        this(Map.of(), Map.of(), Map.of());
    }

    private QuestStats(Map<Identifier, Entry> quests, Map<UUID, Map<Identifier, Integer>> pending,
                       Map<UUID, List<Identifier>> resets) {
        this.quests = new HashMap<>(quests);
        this.pending = new HashMap<>();
        pending.forEach((player, map) -> this.pending.put(player, new HashMap<>(map)));
        this.resets = new HashMap<>();
        resets.forEach((player, list) -> this.resets.put(player, new LinkedHashSet<>(list)));
    }

    private Map<UUID, List<Identifier>> resetsForCodec() {
        Map<UUID, List<Identifier>> map = new HashMap<>();
        resets.forEach((player, set) -> map.put(player, List.copyOf(set)));
        return map;
    }

    public @Nullable Entry get(Identifier quest) {
        return quests.get(quest);
    }

    public Map<Identifier, Entry> quests() {
        return Map.copyOf(quests);
    }

    /** Whether a player has an unlock recorded for a quest they have not completed yet. */
    public boolean isPending(UUID player, Identifier quest) {
        Map<Identifier, Integer> map = pending.get(player);
        return map != null && map.containsKey(quest);
    }

    public int pendingCount(UUID player) {
        Map<Identifier, Integer> map = pending.get(player);
        return map == null ? 0 : map.size();
    }

    /** Whether a quest was reset by an admin after the player completed it and was not completed again since. */
    public boolean isReset(UUID player, Identifier quest) {
        Set<Identifier> set = resets.get(player);
        return set != null && set.contains(quest);
    }

    /**
     * An admin reset a quest for a player. {@code wasCompleted} is whether the player had completed it before the
     * reset: then they stay counted, and the unlock and completion that follow are not counted as a new player.
     * Returns whether anything changed.
     */
    public boolean reset(UUID player, Identifier quest, boolean wasCompleted) {
        if (!wasCompleted) {
            return false;
        }
        Map<Identifier, Integer> map = pending.get(player);
        if (map != null && map.remove(quest) != null && map.isEmpty()) {
            pending.remove(player);
        }
        Set<Identifier> set = resets.computeIfAbsent(player, p -> new LinkedHashSet<>());
        if (set.contains(quest)) {
            return false;
        }
        if (set.size() >= MAX_PENDING) {
            set.remove(set.iterator().next());
        }
        set.add(quest);
        return true;
    }

    /**
     * A player reached a quest they have never completed, at {@code playTime} ticks. Counted once per player: later
     * calls before the completion change nothing, and so does reaching a quest again after an admin reset. Returns
     * whether it was recorded.
     */
    public boolean unlocked(UUID player, Identifier quest, int playTime) {
        if (isReset(player, quest)) {
            return false;
        }
        Map<Identifier, Integer> map = pending.computeIfAbsent(player, p -> new HashMap<>());
        if (map.containsKey(quest) || map.size() >= MAX_PENDING) {
            if (map.isEmpty()) {
                pending.remove(player);
            }
            return false;
        }
        map.put(quest, playTime);
        quests.computeIfAbsent(quest, q -> new Entry()).unlocked++;
        return true;
    }

    /**
     * A player completed a quest at {@code playTime} ticks. {@code first} is whether it is their first completion: only
     * then the player counts as completed and the time since the unlock becomes a sample. A first completion without a
     * recorded unlock (progress from before stats were collected) still counts the player as having reached it. The
     * first completion after an admin reset counts like a repeat: see the class comment.
     */
    public void completed(UUID player, Identifier quest, int playTime, boolean first) {
        Entry entry = quests.computeIfAbsent(quest, q -> new Entry());
        entry.completions++;
        Map<Identifier, Integer> map = pending.get(player);
        Integer since = map == null ? null : map.remove(quest);
        if (map != null && map.isEmpty()) {
            pending.remove(player);
        }
        Set<Identifier> reset = resets.get(player);
        boolean wasReset = reset != null && reset.remove(quest);
        if (reset != null && reset.isEmpty()) {
            resets.remove(player);
        }
        if (!first || wasReset) {
            return;
        }
        entry.completed++;
        if (since == null) {
            entry.unlocked++;
        } else if (playTime >= since) {
            entry.addDuration(playTime - since);
        }
    }

    /** Moves statistics recorded under old quest ids to their current id. Returns whether anything moved. */
    public boolean migrateAliases(Map<Identifier, Identifier> aliases) {
        boolean changed = false;
        for (Map.Entry<Identifier, Identifier> alias : aliases.entrySet()) {
            Entry old = quests.remove(alias.getKey());
            if (old != null) {
                quests.computeIfAbsent(alias.getValue(), q -> new Entry()).mergeFrom(old);
                changed = true;
            }
            for (Map<Identifier, Integer> map : pending.values()) {
                Integer since = map.remove(alias.getKey());
                if (since != null) {
                    map.merge(alias.getValue(), since, Math::min);
                    changed = true;
                }
            }
            for (Set<Identifier> set : resets.values()) {
                if (set.remove(alias.getKey())) {
                    set.add(alias.getValue());
                    changed = true;
                }
            }
        }
        quests.values().removeIf(Entry::isEmpty);
        return changed;
    }

    /** Median of {@code values}, or -1 when empty. */
    public static double median(List<Integer> values) {
        if (values.isEmpty()) {
            return -1;
        }
        int[] sorted = values.stream().mapToInt(Integer::intValue).toArray();
        Arrays.sort(sorted);
        int middle = sorted.length / 2;
        return sorted.length % 2 == 1 ? sorted[middle] : (sorted[middle - 1] + (double) sorted[middle]) / 2.0;
    }
}
