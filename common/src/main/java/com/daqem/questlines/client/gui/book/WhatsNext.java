package com.daqem.questlines.client.gui.book;

import com.daqem.questlines.network.view.CategoryView;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.network.view.QuestlineView;
import com.daqem.questlines.progress.QuestState;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Picks the quests for the "What's next" home page: what can be claimed, what is nearly finished, what was worked on
 * recently, what just unlocked and what to start next. Every quest shows up in at most one section. Pure logic, so it
 * is unit tested.
 */
final class WhatsNext {

    enum Kind {
        CLAIMABLE("questlines.home.claimable", 8),
        ALMOST_DONE("questlines.home.almost_done", 6),
        CONTINUE("questlines.home.continue", 4),
        NEW("questlines.home.new", 6),
        UP_NEXT("questlines.home.up_next", 6);

        final String key;
        final int limit;

        Kind(String key, int limit) {
            this.key = key;
            this.limit = limit;
        }
    }

    /** Quests at or above this fraction of their objectives count as almost done. */
    static final float ALMOST_DONE = 0.5F;

    record Section(Kind kind, List<QuestView> quests) {
    }

    /** Totals for the header: done quests out of all non-optional quests. */
    record Summary(int done, int total, int claimable, int active, int available) {
    }

    private WhatsNext() {
    }

    static List<Section> build(List<QuestlineView> questlines, List<CategoryView> categories,
                               Function<Identifier, List<QuestView>> questsIn, Function<Identifier, QuestState> stateOf,
                               Function<QuestView, Float> progressOf, List<Identifier> recent, Predicate<Identifier> isNew) {
        // Book order: questlines as in the sidebar, quests left to right inside each.
        List<QuestView> ordered = new ArrayList<>();
        for (QuestlineView line : BookNavigation.orderedQuestlines(questlines, categories)) {
            List<QuestView> inLine = new ArrayList<>(questsIn.apply(line.id()));
            inLine.sort(BookNavigation.CANVAS_ORDER);
            ordered.addAll(inLine);
        }
        Set<Identifier> used = new HashSet<>();
        List<Section> sections = new ArrayList<>();

        List<QuestView> claimable = new ArrayList<>();
        for (QuestView quest : ordered) {
            if (stateOf.apply(quest.id()) == QuestState.COMPLETED && !quest.autoClaim()) {
                claimable.add(quest);
            }
        }
        add(sections, used, Kind.CLAIMABLE, claimable);

        List<QuestView> almost = new ArrayList<>();
        for (QuestView quest : ordered) {
            if (stateOf.apply(quest.id()) == QuestState.ACTIVE && progressOf.apply(quest) >= ALMOST_DONE) {
                almost.add(quest);
            }
        }
        almost.sort(Comparator.comparing(progressOf, Comparator.reverseOrder()));
        add(sections, used, Kind.ALMOST_DONE, almost);

        List<QuestView> recentActive = new ArrayList<>();
        for (Identifier id : recent) {
            for (QuestView quest : ordered) {
                if (quest.id().equals(id) && stateOf.apply(id) == QuestState.ACTIVE) {
                    recentActive.add(quest);
                }
            }
        }
        add(sections, used, Kind.CONTINUE, recentActive);

        List<QuestView> fresh = new ArrayList<>();
        List<QuestView> next = new ArrayList<>();
        for (QuestView quest : ordered) {
            QuestState state = stateOf.apply(quest.id());
            boolean startable = state == QuestState.AVAILABLE || state == QuestState.ACTIVE && progressOf.apply(quest) <= 0;
            if (!startable) {
                continue;
            }
            (isNew.test(quest.id()) ? fresh : next).add(quest);
        }
        add(sections, used, Kind.NEW, fresh);
        // Required quests before optional side quests.
        next.sort(Comparator.comparing(QuestView::optional));
        add(sections, used, Kind.UP_NEXT, next);
        return sections;
    }

    private static void add(List<Section> sections, Set<Identifier> used, Kind kind, List<QuestView> candidates) {
        List<QuestView> picked = new ArrayList<>();
        for (QuestView quest : candidates) {
            if (picked.size() >= kind.limit) {
                break;
            }
            if (used.add(quest.id())) {
                picked.add(quest);
            }
        }
        if (!picked.isEmpty()) {
            sections.add(new Section(kind, List.copyOf(picked)));
        }
    }

    static Summary summary(List<QuestView> quests, Function<Identifier, QuestState> stateOf) {
        int done = 0;
        int total = 0;
        int claimable = 0;
        int active = 0;
        int available = 0;
        for (QuestView quest : quests) {
            QuestState state = stateOf.apply(quest.id());
            if (!quest.optional()) {
                total++;
                if (state.isDone()) {
                    done++;
                }
            }
            switch (state) {
                case COMPLETED -> {
                    if (!quest.autoClaim()) {
                        claimable++;
                    }
                }
                case ACTIVE -> active++;
                case AVAILABLE -> available++;
                default -> {
                }
            }
        }
        return new Summary(done, total, claimable, active, available);
    }
}
