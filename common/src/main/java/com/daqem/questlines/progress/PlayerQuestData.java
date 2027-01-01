package com.daqem.questlines.progress;

import com.daqem.questlines.book.QuestBook;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStackTemplate;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * All quest progress of one player. Progress for quests that no longer exist is kept, so a temporarily broken pack
 * update loses nothing.
 *
 * <p>The stored record reads and writes only the player's own progress. Team and server scoped quests keep their
 * progress in a shared holder: {@link #routed} gives a view of the same record that reaches it, which is what the
 * engine works with. The record itself never changes its routing.
 */
public class PlayerQuestData {

    public static final Codec<PlayerQuestData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.unboundedMap(Identifier.CODEC, QuestProgress.CODEC).optionalFieldOf("quests", Map.of()).forGetter(data -> data.store.quests),
            Identifier.CODEC.listOf().optionalFieldOf("pinned", List.of()).forGetter(data -> List.copyOf(data.store.pinned)),
            Identifier.CODEC.listOf().optionalFieldOf("force_unlocked", List.of()).forGetter(data -> List.copyOf(data.store.forceUnlocked)),
            Identifier.CODEC.listOf().optionalFieldOf("conditions_met", List.of()).forGetter(data -> List.copyOf(data.store.conditionsMet)),
            ItemStackTemplate.CODEC.listOf().optionalFieldOf("inbox", List.of()).forGetter(data -> List.copyOf(data.store.inbox)),
            Codec.BOOL.optionalFieldOf("received_book", false).forGetter(data -> data.store.receivedBook),
            Codec.STRING.listOf().optionalFieldOf("stages", List.of()).forGetter(data -> List.copyOf(data.store.stages)),
            Identifier.CODEC.listOf().optionalFieldOf("locked", List.of()).forGetter(data -> List.copyOf(data.store.locked)),
            Codec.BOOL.optionalFieldOf("progress_locked", false).forGetter(data -> data.store.progressLocked),
            Codec.BOOL.optionalFieldOf("rewards_frozen", false).forGetter(data -> data.store.rewardsFrozen),
            Codec.STRING.optionalFieldOf("team").forGetter(data -> Optional.ofNullable(data.store.team)),
            Codec.unboundedMap(Identifier.CODEC, QuestProgress.CODEC).optionalFieldOf("personal", Map.of()).forGetter(data -> data.store.personal)
    ).apply(instance, (quests, pinned, forceUnlocked, conditionsMet, inbox, receivedBook, stages, locked, progressLocked,
            rewardsFrozen, team, personal) -> new PlayerQuestData(new Store(quests, pinned, forceUnlocked, conditionsMet,
            inbox, receivedBook, stages, locked, progressLocked, rewardsFrozen, team.orElse(null), personal), null)));

    /** Value of {@link #team()} for a player known to have no team. */
    public static final String NO_TEAM = "";

    /** The saved state, shared by the stored record and every routed view of it. */
    private final Store store;
    /** Where team and server scoped quests keep their progress; {@code null} for the stored record itself. */
    private final @Nullable Shared shared;

    /** Finds the holder of team and server scoped quests for this player. */
    @FunctionalInterface
    public interface Shared {
        /** The holder of a quest's shared progress, or {@code null} when the player owns the quest's progress. */
        @Nullable PlayerQuestData holder(Identifier quest);
    }

    public PlayerQuestData() {
        this(new Store(Map.of(), List.of(), List.of(), List.of(), List.of(), false, List.of(), List.of(), false, false,
                null, Map.of()), null);
    }

    private PlayerQuestData(Store store, @Nullable Shared shared) {
        this.store = store;
        this.shared = shared;
    }

    /**
     * A view of this record that routes team and server scoped quests to their shared holder: objective counts,
     * completion and timers of those quests live in the holder, while reward claims stay in this player's data.
     * Everything else reads and writes this record.
     */
    public PlayerQuestData routed(Shared shared) {
        return new PlayerQuestData(store, shared);
    }

    /**
     * A deep copy that shares no state with this record, without the shared-holder routing. Used by playtest mode
     * (see {@link com.daqem.questlines.engine.Playtest}) so a sandbox can never write into real progress.
     */
    public PlayerQuestData copy() {
        return new PlayerQuestData(store.copy(), null);
    }

    /**
     * Whether an admin froze this quest's progress for the player: objectives stop counting and the quest does not
     * complete on its own, until unlocked. Admin commands still change it. Locks are kept when progress is reset.
     */
    public boolean isLocked(Identifier quest) {
        return store.progressLocked || store.locked.contains(quest);
    }

    /** Quests locked one by one; mutate through the engine so the player's client and holder follow. */
    public Set<Identifier> locked() {
        return store.locked;
    }

    /** Whether every quest of the player is locked. */
    public boolean progressLocked() {
        return store.progressLocked;
    }

    public void setProgressLocked(boolean progressLocked) {
        store.progressLocked = progressLocked;
    }

    /** Whether an admin froze the player's rewards: nothing is claimed, automatically or by hand, until unfrozen. */
    public boolean rewardsFrozen() {
        return store.rewardsFrozen;
    }

    public void setRewardsFrozen(boolean rewardsFrozen) {
        store.rewardsFrozen = rewardsFrozen;
    }

    /** The team (provider-prefixed id) at the last check, {@link #NO_TEAM} without one, or null if never checked. */
    public @Nullable String team() {
        return store.team;
    }

    public void setTeam(@Nullable String team) {
        store.team = team;
    }

    /** The player's own progress of team quests, set aside while they are in a team. */
    public Map<Identifier, QuestProgress> personal() {
        return store.personal;
    }

    /** This player's own stored record of a quest, ignoring any shared holder, or null. */
    public @Nullable QuestProgress own(Identifier quest) {
        return store.quests.get(quest);
    }

    /** Replaces this player's own stored record of a quest; {@code null} or an empty record removes it. */
    public void setOwn(Identifier quest, @Nullable QuestProgress progress) {
        if (progress == null || progress.isEmpty()) {
            store.quests.remove(quest);
        } else {
            store.quests.put(quest, progress);
        }
    }

    /** The player's own stages (see {@link com.daqem.questlines.engine.Stages}), sorted. Mutate through Stages. */
    public Set<String> stages() {
        return store.stages;
    }

    private @Nullable PlayerQuestData holder(Identifier quest) {
        return shared == null ? null : shared.holder(quest);
    }

    /** Progress for a quest, or an empty progress object that is not stored. */
    public QuestProgress get(Identifier quest) {
        QuestProgress progress = store.quests.get(quest);
        PlayerQuestData holder = holder(quest);
        if (holder != null) {
            return new LinkedProgress(holder.get(quest), progress != null ? progress : new QuestProgress());
        }
        return progress != null ? progress : new QuestProgress();
    }

    /** Progress for a quest, created and stored if missing. */
    public QuestProgress getOrCreate(Identifier quest) {
        QuestProgress own = store.quests.computeIfAbsent(quest, id -> new QuestProgress());
        PlayerQuestData holder = holder(quest);
        return holder != null ? new LinkedProgress(holder.getOrCreate(quest), own) : own;
    }

    /**
     * Resets a quest; for a team or server quest this also resets the shared progress. Returns whether anything was
     * stored for it.
     */
    public boolean reset(Identifier quest) {
        PlayerQuestData holder = holder(quest);
        boolean had = holder != null && holder.reset(quest);
        had |= store.quests.remove(quest) != null;
        had |= store.personal.remove(quest) != null;
        had |= store.forceUnlocked.remove(quest);
        had |= store.conditionsMet.remove(quest);
        return had;
    }

    /** Resets every quest in {@code shared} as well as all of this player's own progress. */
    public void resetAll(Iterable<Identifier> sharedQuests) {
        for (Identifier quest : sharedQuests) {
            PlayerQuestData holder = holder(quest);
            if (holder != null) {
                holder.reset(quest);
            }
        }
        resetAll();
    }

    public void resetAll() {
        store.quests.clear();
        store.personal.clear();
        store.forceUnlocked.clear();
        store.conditionsMet.clear();
    }

    public Set<Identifier> pinned() {
        return store.pinned;
    }

    public Set<Identifier> forceUnlocked() {
        return store.forceUnlocked;
    }

    public boolean isForceUnlocked(Identifier quest) {
        return store.forceUnlocked.contains(quest);
    }

    public Set<Identifier> conditionsMet() {
        return store.conditionsMet;
    }

    public boolean isConditionsMet(Identifier quest) {
        return store.conditionsMet.contains(quest);
    }

    /** Overflow item rewards waiting to be collected when the player has inventory space. */
    public List<ItemStackTemplate> inbox() {
        return store.inbox;
    }

    public boolean receivedBook() {
        return store.receivedBook;
    }

    public void setReceivedBook(boolean receivedBook) {
        store.receivedBook = receivedBook;
    }

    public void cleanUp() {
        store.quests.values().removeIf(QuestProgress::isEmpty);
    }

    /** Migrates any saved progress stored under a quest's alias id to its canonical quest id. */
    public void migrateAliases(QuestBook book) {
        Map<Identifier, Identifier> aliases = book.aliases();
        if (aliases.isEmpty()) {
            return;
        }
        for (Map.Entry<Identifier, Identifier> entry : aliases.entrySet()) {
            QuestProgress legacy = store.quests.remove(entry.getKey());
            if (legacy != null && !legacy.isEmpty()) {
                getOrCreate(entry.getValue()).mergeFrom(legacy);
            }
            if (store.pinned.remove(entry.getKey())) {
                store.pinned.add(entry.getValue());
            }
            if (store.forceUnlocked.remove(entry.getKey())) {
                store.forceUnlocked.add(entry.getValue());
            }
            if (store.conditionsMet.remove(entry.getKey())) {
                store.conditionsMet.add(entry.getValue());
            }
            if (store.locked.remove(entry.getKey())) {
                store.locked.add(entry.getValue());
            }
        }
    }

    /** The saved fields of a player's progress. */
    private static final class Store {
        private final Map<Identifier, QuestProgress> quests;
        private final Set<Identifier> pinned;
        private final Set<Identifier> forceUnlocked;
        private final Set<Identifier> conditionsMet;
        private final List<ItemStackTemplate> inbox;
        private boolean receivedBook;
        private final Set<String> stages;
        /** Admin locks: quests whose progress does not count, see {@link PlayerQuestData#isLocked}. */
        private final Set<Identifier> locked;
        private boolean progressLocked;
        private boolean rewardsFrozen;
        /** The team the player was in at the last check, {@link #NO_TEAM}, or {@code null} before the first check. */
        private @Nullable String team;
        /** The player's own progress of team quests from before they joined their team. */
        private final Map<Identifier, QuestProgress> personal;

        private Store(Map<Identifier, QuestProgress> quests, List<Identifier> pinned, List<Identifier> forceUnlocked,
                      List<Identifier> conditionsMet, List<ItemStackTemplate> inbox, boolean receivedBook,
                      List<String> stages, List<Identifier> locked, boolean progressLocked, boolean rewardsFrozen,
                      @Nullable String team, Map<Identifier, QuestProgress> personal) {
            this.quests = new HashMap<>(quests);
            this.pinned = new LinkedHashSet<>(pinned);
            this.forceUnlocked = new LinkedHashSet<>(forceUnlocked);
            this.conditionsMet = new LinkedHashSet<>(conditionsMet);
            this.inbox = new ArrayList<>(inbox);
            this.receivedBook = receivedBook;
            this.stages = new TreeSet<>(stages);
            this.locked = new LinkedHashSet<>(locked);
            this.progressLocked = progressLocked;
            this.rewardsFrozen = rewardsFrozen;
            this.team = team;
            this.personal = new HashMap<>(personal);
        }

        private Store copy() {
            Map<Identifier, QuestProgress> questsCopy = new HashMap<>();
            quests.forEach((id, progress) -> questsCopy.put(id, progress.copy()));
            Map<Identifier, QuestProgress> personalCopy = new HashMap<>();
            personal.forEach((id, progress) -> personalCopy.put(id, progress.copy()));
            return new Store(questsCopy, List.copyOf(pinned), List.copyOf(forceUnlocked), List.copyOf(conditionsMet),
                    List.copyOf(inbox), receivedBook, List.copyOf(stages), List.copyOf(locked), progressLocked,
                    rewardsFrozen, team, personalCopy);
        }
    }
}
