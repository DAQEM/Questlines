package com.daqem.questlines.client.gui.book;

import com.daqem.questlines.network.view.CategoryView;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.network.view.QuestlineView;
import com.daqem.questlines.progress.QuestState;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

/**
 * Pure navigation helpers for cycling through actionable quests in the quest book.
 */
final class BookNavigation {

    static final Comparator<QuestView> CANVAS_ORDER = Comparator
            .comparingDouble(QuestView::x)
            .thenComparingDouble(QuestView::y)
            .thenComparing(q -> q.id().toString());

    record NextTarget(QuestView quest, int index, int total) {
    }

    private BookNavigation() {
    }

    /** Returns questlines in the exact top-to-bottom order shown in the sidebar. */
    static List<QuestlineView> orderedQuestlines(List<QuestlineView> questlines, List<CategoryView> categories) {
        List<QuestlineView> ordered = new ArrayList<>(questlines.size());
        Set<Identifier> seen = new HashSet<>();
        for (QuestlineView line : questlines) {
            if (line.category().isEmpty() && seen.add(line.id())) {
                ordered.add(line);
            }
        }
        for (CategoryView category : categories) {
            for (QuestlineView line : questlines) {
                if (line.category().isPresent() && line.category().get().equals(category.id()) && seen.add(line.id())) {
                    ordered.add(line);
                }
            }
        }
        for (QuestlineView line : questlines) {
            if (seen.add(line.id())) {
                ordered.add(line);
            }
        }
        return ordered;
    }

    /** Priority tier for actionable quests (lower is higher priority), or -1 if not actionable. */
    static int priority(QuestView quest, QuestState state) {
        if (state == QuestState.COMPLETED && !quest.autoClaim()) {
            return 0;
        }
        if (state == QuestState.AVAILABLE) {
            return 1;
        }
        if (state == QuestState.ACTIVE) {
            return 2;
        }
        return -1;
    }

    /**
     * Builds the deterministic circular list of all actionable quests across the book: grouped by questline in sidebar
     * order, and within each questline sorted by priority (claimable, available, active) then canvas position.
     */
    static List<QuestView> actionableRing(
            List<QuestlineView> questlines,
            List<CategoryView> categories,
            Function<Identifier, List<QuestView>> questsInLine,
            Function<Identifier, QuestState> stateOf
    ) {
        List<QuestView> ring = new ArrayList<>();
        for (QuestlineView line : orderedQuestlines(questlines, categories)) {
            List<QuestView> inLine = new ArrayList<>();
            for (QuestView quest : questsInLine.apply(line.id())) {
                if (priority(quest, stateOf.apply(quest.id())) >= 0) {
                    inLine.add(quest);
                }
            }
            inLine.sort(Comparator.<QuestView>comparingInt(q -> priority(q, stateOf.apply(q.id()))).thenComparing(CANVAS_ORDER));
            ring.addAll(inLine);
        }
        return ring;
    }

    /**
     * Picks the next actionable quest to jump to. When the currently selected quest is in the ring, advances by one
     * slot (wrapping around across all questlines) so every actionable quest is visited in order. When nothing
     * actionable is selected, prefers the first actionable quest in the current questline before falling back to the
     * highest-priority actionable quest in the book.
     */
    static @Nullable NextTarget findNext(
            List<QuestView> ring,
            Function<Identifier, QuestState> stateOf,
            @Nullable Identifier currentLine,
            @Nullable Identifier selected
    ) {
        if (ring.isEmpty()) {
            return null;
        }
        if (selected != null) {
            for (int i = 0; i < ring.size(); i++) {
                if (ring.get(i).id().equals(selected)) {
                    if (ring.size() == 1) {
                        return null;
                    }
                    int next = (i + 1) % ring.size();
                    return new NextTarget(ring.get(next), next, ring.size());
                }
            }
        }
        if (currentLine != null) {
            for (int i = 0; i < ring.size(); i++) {
                if (ring.get(i).questline().equals(currentLine)) {
                    return new NextTarget(ring.get(i), i, ring.size());
                }
            }
        }
        int bestIdx = 0;
        int bestPriority = priority(ring.getFirst(), stateOf.apply(ring.getFirst().id()));
        for (int i = 1; i < ring.size(); i++) {
            int p = priority(ring.get(i), stateOf.apply(ring.get(i).id()));
            if (p < bestPriority) {
                bestPriority = p;
                bestIdx = i;
            }
        }
        return new NextTarget(ring.get(bestIdx), bestIdx, ring.size());
    }
}
