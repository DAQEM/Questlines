package com.daqem.questlines.client.gui.book;

import com.daqem.questlines.network.view.ObjectiveView;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.network.view.RewardView;
import com.daqem.questlines.progress.QuestState;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

/**
 * Canvas and list filters: state chips plus the search text. Quests that do not match are dimmed on the canvas and
 * left out of the list view. Pure logic, so it is unit tested.
 */
final class QuestFilter {

    /** The state chips above the canvas. Locked, failed and excluded quests only show when no chip is on. */
    enum Category {
        /** Unlocked but not started: waiting to be accepted, or active without any progress yet. */
        AVAILABLE("questlines.screen.filter.available"),
        /** Active with some objective progress. */
        IN_PROGRESS("questlines.screen.filter.in_progress"),
        /** Completed, rewards waiting to be claimed. */
        CLAIMABLE("questlines.screen.filter.claimable"),
        /** Completed and claimed (or claimed automatically). */
        COMPLETED("questlines.screen.filter.completed");

        final String key;

        Category(String key) {
            this.key = key;
        }

        static @Nullable Category of(QuestView quest, QuestState state, float progress) {
            return switch (state) {
                case AVAILABLE -> AVAILABLE;
                case ACTIVE -> progress > 0 ? IN_PROGRESS : AVAILABLE;
                case COMPLETED -> quest.autoClaim() ? COMPLETED : CLAIMABLE;
                case CLAIMED -> COMPLETED;
                case LOCKED, EXCLUDED, FAILED -> null;
            };
        }
    }

    private final Set<Category> categories;
    private final String query;

    QuestFilter(Set<Category> categories, String query) {
        this.categories = categories.isEmpty() ? EnumSet.noneOf(Category.class) : EnumSet.copyOf(categories);
        this.query = query.trim().toLowerCase(Locale.ROOT);
    }

    static final QuestFilter NONE = new QuestFilter(Set.of(), "");

    /** Whether anything is filtered at all. */
    boolean active() {
        return !categories.isEmpty() || !query.isEmpty();
    }

    boolean hasQuery() {
        return !query.isEmpty();
    }

    boolean matches(QuestView quest, QuestState state, float progress) {
        if (!categories.isEmpty()) {
            Category category = Category.of(quest, state, progress);
            if (category == null || !categories.contains(category)) {
                return false;
            }
        }
        return query.isEmpty() || matchesQuery(quest, query);
    }

    /**
     * Matches the lower-case {@code query} against the title, subtitle, id, tags and the text of objectives and
     * rewards (so "diamond" finds quests that reward diamonds). {@code #tag} matches tags only.
     */
    static boolean matchesQuery(QuestView quest, String query) {
        if (query.startsWith("#") && query.length() > 1) {
            String tag = query.substring(1);
            for (String questTag : quest.tags()) {
                if (questTag.toLowerCase(Locale.ROOT).contains(tag)) {
                    return true;
                }
            }
            return false;
        }
        if (contains(quest.title(), query) || contains(quest.subtitle(), query)
                || quest.id().toString().toLowerCase(Locale.ROOT).contains(query)) {
            return true;
        }
        for (String tag : quest.tags()) {
            if (tag.toLowerCase(Locale.ROOT).contains(query)) {
                return true;
            }
        }
        for (ObjectiveView objective : quest.objectives()) {
            if (contains(objective.text(), query)) {
                return true;
            }
        }
        for (RewardView reward : quest.rewards()) {
            if (contains(reward.text(), query)) {
                return true;
            }
            for (RewardView.Option option : reward.options()) {
                if (contains(option.text(), query)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean contains(Component text, String query) {
        return text.getString().toLowerCase(Locale.ROOT).contains(query);
    }
}
