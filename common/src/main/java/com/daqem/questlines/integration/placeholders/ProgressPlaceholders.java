package com.daqem.questlines.integration.placeholders;

import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.objective.Objective;
import com.daqem.questlines.engine.QuestStates;
import com.daqem.questlines.progress.PlayerQuestData;
import com.daqem.questlines.progress.QuestProgress;
import com.daqem.questlines.progress.QuestState;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;

/**
 * The values behind Questlines' placeholders (see {@link PlaceholdersCompat}), computed from the book and a player's
 * progress. Free of placeholder mod classes so it can be tested and reused by other integrations.
 */
public final class ProgressPlaceholders {

    private ProgressPlaceholders() {
    }

    public static int completed(QuestBook book, PlayerQuestData data) {
        return completed(book.quests(), data);
    }

    public static int total(QuestBook book) {
        return book.quests().size();
    }

    /** Completed quests in percent of all quests, rounded down; 0 for an empty book. */
    public static int percent(QuestBook book, PlayerQuestData data) {
        return percent(completed(book, data), total(book));
    }

    public static int questlineCompleted(QuestBook book, PlayerQuestData data, Identifier questline) {
        return completed(book.questsIn(questline), data);
    }

    public static int questlineTotal(QuestBook book, Identifier questline) {
        return book.questsIn(questline).size();
    }

    public static int questlinePercent(QuestBook book, PlayerQuestData data, Identifier questline) {
        return percent(questlineCompleted(book, data, questline), questlineTotal(book, questline));
    }

    /** Completed quests whose rewards wait to be claimed. */
    public static int claimable(QuestBook book, PlayerQuestData data) {
        int count = 0;
        for (Quest quest : book.quests()) {
            if (QuestStates.state(book, data, quest) == QuestState.COMPLETED) {
                count++;
            }
        }
        return count;
    }

    /**
     * The quest the player follows: the first pinned quest that still has objectives to do, otherwise the first active
     * quest with progress, otherwise none.
     */
    public static @Nullable Quest tracked(QuestBook book, PlayerQuestData data) {
        for (Identifier id : data.pinned()) {
            Quest quest = book.quest(id);
            if (quest != null && QuestStates.state(book, data, quest) == QuestState.ACTIVE) {
                return quest;
            }
        }
        for (Quest quest : book.quests()) {
            if (QuestStates.state(book, data, quest) == QuestState.ACTIVE && QuestStates.isStarted(data, quest.id())) {
                return quest;
            }
        }
        return null;
    }

    /** {@code done/total} objectives of a quest, counting only objectives that are required. */
    public static String objectiveProgress(Quest quest, PlayerQuestData data) {
        QuestProgress progress = data.get(quest.id());
        int done = 0;
        int total = 0;
        for (Objective objective : quest.objectives()) {
            if (objective.optional()) {
                continue;
            }
            total++;
            if (progress.count(objective.id()) >= objective.count()) {
                done++;
            }
        }
        return done + "/" + total;
    }

    private static int completed(Collection<Quest> quests, PlayerQuestData data) {
        int count = 0;
        for (Quest quest : quests) {
            if (QuestStates.isCompleted(data, quest.id())) {
                count++;
            }
        }
        return count;
    }

    static int percent(int done, int total) {
        return total <= 0 ? 0 : (int) (100L * done / total);
    }
}
