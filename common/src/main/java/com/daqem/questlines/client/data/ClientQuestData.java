package com.daqem.questlines.client.data;

import com.daqem.questlines.book.Appearance;
import com.daqem.questlines.book.ObjectiveOrder;
import com.daqem.questlines.book.Requirement;
import com.daqem.questlines.client.config.QuestlinesClientConfig;
import com.daqem.questlines.network.view.BookView;
import com.daqem.questlines.network.view.CategoryView;
import com.daqem.questlines.network.view.ObjectiveView;
import com.daqem.questlines.network.view.QuestProgressView;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.network.view.QuestlineView;
import com.daqem.questlines.network.view.RequirementView;
import com.daqem.questlines.network.view.RewardView;
import com.daqem.questlines.progress.QuestState;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStackTemplate;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * The client's copy of the quest book and the local player's progress. Screens and the HUD read from here and
 * register a listener to redraw when it changes.
 */
public final class ClientQuestData {

    private static final List<Runnable> LISTENERS = new CopyOnWriteArrayList<>();
    private static final List<Runnable> BOOK_LISTENERS = new CopyOnWriteArrayList<>();
    private static final List<Consumer<List<ProgressDelta>>> PROGRESS_LISTENERS = new CopyOnWriteArrayList<>();
    private static final int MAX_RECENT = 8;

    public record ProgressDelta(QuestView quest, ObjectiveView objective, int newCount) {
    }

    private static Optional<Component> bookTitle = Optional.empty();
    private static Appearance bookAppearance = Appearance.NONE;
    private static List<CategoryView> categories = List.of();
    private static List<QuestlineView> questlines = List.of();
    private static Map<Identifier, QuestlineView> questlinesById = Map.of();
    private static Map<Identifier, QuestView> quests = Map.of();
    private static final Map<Identifier, QuestProgressView> PROGRESS = new HashMap<>();
    private static final LinkedList<Identifier> RECENT_PROGRESSED = new LinkedList<>();
    private static final Set<Identifier> DISMISSED_AUTO_TRACK = new HashSet<>();
    private static Map<Identifier, List<QuestView>> questsByLine = Map.of();
    private static Map<Identifier, List<Identifier>> dependents = Map.of();
    private static List<ItemStackTemplate> inbox = List.of();

    private ClientQuestData() {
    }

    public static void setBook(BookView book) {
        bookTitle = book.title();
        bookAppearance = book.appearance();
        categories = book.categories().stream()
                .sorted(Comparator.comparingInt(CategoryView::order).thenComparing(cat -> cat.id().toString()))
                .toList();
        questlines = book.questlines().stream()
                .sorted(Comparator.comparingInt(QuestlineView::order).thenComparing(line -> line.id().toString()))
                .toList();
        Map<Identifier, QuestlineView> lineMap = new LinkedHashMap<>();
        questlines.forEach(line -> lineMap.put(line.id(), line));
        questlinesById = lineMap;
        Map<Identifier, QuestView> questMap = new LinkedHashMap<>();
        Map<Identifier, List<QuestView>> byLine = new HashMap<>();
        Map<Identifier, List<Identifier>> deps = new HashMap<>();
        for (QuestView quest : book.quests()) {
            questMap.put(quest.id(), quest);
            byLine.computeIfAbsent(quest.questline(), id -> new ArrayList<>()).add(quest);
            for (RequirementView required : quest.requires()) {
                if (required.kind() != Requirement.Kind.QUESTLINE) {
                    deps.computeIfAbsent(required.target(), id -> new ArrayList<>()).add(quest.id());
                }
            }
        }
        quests = questMap;
        questsByLine = byLine;
        dependents = deps;
        PROGRESS.clear();
        for (QuestProgressView progress : book.progress()) {
            if (progress.pinned()) {
                DISMISSED_AUTO_TRACK.remove(progress.quest());
            }
            PROGRESS.put(progress.quest(), progress);
        }
        inbox = List.copyOf(book.inbox());
        fire();
        for (Runnable listener : BOOK_LISTENERS) {
            listener.run();
        }
    }

    public static void updateProgress(List<QuestProgressView> updates) {
        List<ProgressDelta> deltas = new ArrayList<>();
        for (QuestProgressView progress : updates) {
            QuestView quest = quests.get(progress.quest());
            if (quest == null) {
                continue;
            }
            QuestProgressView previous = PROGRESS.get(progress.quest());
            for (ObjectiveView obj : quest.objectives()) {
                int oldCount = previous == null ? 0 : previous.count(obj.id());
                int newCount = progress.count(obj.id());
                if (newCount > oldCount) {
                    deltas.add(new ProgressDelta(quest, obj, Math.min(newCount, obj.count())));
                    recordRecent(quest.id());
                }
            }
            if (progress.pinned()) {
                DISMISSED_AUTO_TRACK.remove(progress.quest());
            } else if (previous != null && previous.pinned()) {
                // Explicitly unpinning a quest should also keep it from lingering as auto-tracked.
                RECENT_PROGRESSED.remove(progress.quest());
                DISMISSED_AUTO_TRACK.add(progress.quest());
            }
            PROGRESS.put(progress.quest(), progress);
        }
        fire();
        if (!deltas.isEmpty()) {
            for (Consumer<List<ProgressDelta>> listener : PROGRESS_LISTENERS) {
                listener.accept(deltas);
            }
        }
    }

    private static void recordRecent(Identifier questId) {
        if (DISMISSED_AUTO_TRACK.contains(questId)) {
            return;
        }
        RECENT_PROGRESSED.remove(questId);
        RECENT_PROGRESSED.addFirst(questId);
        while (RECENT_PROGRESSED.size() > MAX_RECENT) {
            RECENT_PROGRESSED.removeLast();
        }
    }

    /** Hides an auto-tracked quest from the HUD until the player explicitly pins it again. */
    public static void dismissAutoTrack(Identifier questId) {
        boolean changed = RECENT_PROGRESSED.remove(questId);
        changed |= DISMISSED_AUTO_TRACK.add(questId);
        if (changed) {
            fire();
        }
    }

    /** Allows a previously dismissed quest to be tracked again (called when manually pinning). */
    public static void allowAutoTrack(Identifier questId) {
        DISMISSED_AUTO_TRACK.remove(questId);
    }

    /** Whether {@code questId} is currently auto-tracked on the HUD (not manually pinned). */
    public static boolean isAutoTracked(Identifier questId) {
        if (!QuestlinesClientConfig.HUD_AUTO_TRACK.get() || isPinned(questId) || DISMISSED_AUTO_TRACK.contains(questId)) {
            return false;
        }
        if (!RECENT_PROGRESSED.contains(questId)) {
            return false;
        }
        QuestView quest = quests.get(questId);
        if (quest == null) {
            return false;
        }
        QuestState state = state(questId);
        boolean claimable = state == QuestState.COMPLETED && !quest.autoClaim() && QuestlinesClientConfig.HUD_SHOW_CLAIMABLE.get();
        return state == QuestState.ACTIVE || claimable;
    }

    public static void clear() {
        RECENT_PROGRESSED.clear();
        DISMISSED_AUTO_TRACK.clear();
        setBook(BookView.EMPTY);
    }

    /** Theme, allowed themes and default canvas background from {@code book.json}. */
    public static Appearance bookAppearance() {
        return bookAppearance;
    }

    public static Optional<Component> bookTitle() {
        return bookTitle;
    }

    public static List<ItemStackTemplate> inbox() {
        return inbox;
    }

    public static List<CategoryView> categories() {
        return categories;
    }

    public static List<QuestlineView> questlines() {
        return questlines;
    }

    public static @Nullable QuestlineView questline(Identifier id) {
        return questlinesById.get(id);
    }

    public static List<QuestView> questsIn(Identifier questline) {
        return questsByLine.getOrDefault(questline, List.of());
    }

    /** A questline's icon: its own, else the first quest icon in it; empty when neither has one. */
    public static Optional<ItemStackTemplate> questlineIcon(QuestlineView line) {
        if (line.icon().isPresent()) {
            return line.icon();
        }
        for (QuestView quest : questsIn(line.id())) {
            if (quest.icon().isPresent()) {
                return quest.icon();
            }
        }
        return Optional.empty();
    }

    public static @Nullable QuestView quest(Identifier id) {
        return quests.get(id);
    }

    public static List<QuestView> allQuests() {
        return List.copyOf(quests.values());
    }

    public static List<QuestView> recentProgressed() {
        List<QuestView> result = new ArrayList<>();
        for (Identifier id : RECENT_PROGRESSED) {
            QuestView quest = quests.get(id);
            if (quest != null) {
                result.add(quest);
            }
        }
        return result;
    }

    public static List<Identifier> dependentsOf(Identifier id) {
        return dependents.getOrDefault(id, List.of());
    }

    public static @Nullable QuestProgressView progress(Identifier id) {
        return PROGRESS.get(id);
    }

    public static QuestState state(Identifier id) {
        QuestProgressView progress = PROGRESS.get(id);
        return progress == null ? QuestState.LOCKED : progress.state();
    }

    /**
     * Completed at least once. A repeating quest that started over still counts, as in
     * {@link com.daqem.questlines.engine.QuestStates#isCompleted}.
     */
    public static boolean isCompleted(Identifier id) {
        QuestProgressView progress = PROGRESS.get(id);
        return progress != null && (progress.state().isDone() || progress.completions() > 0);
    }

    public static int count(Identifier quest, String objective) {
        QuestProgressView progress = PROGRESS.get(quest);
        return progress == null ? 0 : progress.count(objective);
    }

    public static boolean isObjectiveUnlocked(QuestView quest, int index) {
        if (state(quest.id()).isDone() || quest.objectivesOrder() == ObjectiveOrder.ANY) {
            return true;
        }
        List<ObjectiveView> objectives = quest.objectives();
        for (int i = 0; i < index && i < objectives.size(); i++) {
            ObjectiveView earlier = objectives.get(i);
            if (!earlier.optional() && count(quest.id(), earlier.id()) < earlier.count()) {
                return false;
            }
        }
        return true;
    }

    public static boolean isPinned(Identifier quest) {
        QuestProgressView progress = PROGRESS.get(quest);
        return progress != null && progress.pinned();
    }

    public static List<QuestView> pinned() {
        List<QuestView> result = new ArrayList<>();
        for (QuestView quest : quests.values()) {
            if (isPinned(quest.id())) {
                result.add(quest);
            }
        }
        return result;
    }

    /** Number of completed but unclaimed quests, optionally limited to one questline. */
    public static int claimable(@Nullable Identifier questline) {
        int count = 0;
        for (QuestView quest : quests.values()) {
            if ((questline == null || quest.questline().equals(questline)) && state(quest.id()) == QuestState.COMPLETED) {
                count++;
            }
        }
        return count;
    }

    /** Number of completed quests that can be claimed in bulk without picking a choice reward. */
    public static int claimableWithoutChoice() {
        int count = 0;
        for (QuestView quest : quests.values()) {
            if (state(quest.id()) == QuestState.COMPLETED && !hasChoiceReward(quest)) {
                count++;
            }
        }
        return count;
    }

    public static boolean hasChoiceReward(QuestView quest) {
        for (RewardView reward : quest.rewards()) {
            if (reward.kind() == RewardView.Kind.CHOICE) {
                return true;
            }
        }
        return false;
    }

    public static void addListener(Runnable listener) {
        LISTENERS.add(listener);
    }

    /** Runs after a whole new book arrived (join, reload, admin view), not after progress updates. */
    public static void addBookListener(Runnable listener) {
        BOOK_LISTENERS.add(listener);
    }

    public static void removeListener(Runnable listener) {
        LISTENERS.remove(listener);
    }

    public static void addProgressListener(Consumer<List<ProgressDelta>> listener) {
        PROGRESS_LISTENERS.add(listener);
    }

    private static void fire() {
        for (Runnable listener : LISTENERS) {
            listener.run();
        }
    }
}
