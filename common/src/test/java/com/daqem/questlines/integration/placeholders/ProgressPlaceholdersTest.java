package com.daqem.questlines.integration.placeholders;

import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.progress.PlayerQuestData;
import com.daqem.questlines.support.TestQuests;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ProgressPlaceholdersTest {

    private static final Quest FIRST = TestQuests.quest("first").objective("a", 1, false).reward().build();
    private static final Quest SECOND = TestQuests.quest("second").requires("first").objective("a", 2, false)
            .objective("b", 1, false).objective("bonus", 1, true).build();
    private static final Quest OTHER = TestQuests.quest("other").questline("other_line").objective("a", 1, false).build();
    private static final QuestBook BOOK = TestQuests.book(FIRST, SECOND, OTHER);

    private static void complete(PlayerQuestData data, Quest quest) {
        data.getOrCreate(quest.id()).setCompletedAt(1L);
    }

    @Test
    void countsCompletedQuestsOverall() {
        PlayerQuestData data = new PlayerQuestData();
        assertEquals(0, ProgressPlaceholders.completed(BOOK, data));
        assertEquals(3, ProgressPlaceholders.total(BOOK));
        assertEquals(0, ProgressPlaceholders.percent(BOOK, data));
        complete(data, FIRST);
        assertEquals(1, ProgressPlaceholders.completed(BOOK, data));
        assertEquals(33, ProgressPlaceholders.percent(BOOK, data));
        assertEquals(0, ProgressPlaceholders.percent(QuestBook.EMPTY, data));
    }

    @Test
    void countsPerQuestline() {
        PlayerQuestData data = new PlayerQuestData();
        complete(data, FIRST);
        assertEquals(1, ProgressPlaceholders.questlineCompleted(BOOK, data, TestQuests.LINE));
        assertEquals(2, ProgressPlaceholders.questlineTotal(BOOK, TestQuests.LINE));
        assertEquals(50, ProgressPlaceholders.questlinePercent(BOOK, data, TestQuests.LINE));
        assertEquals(0, ProgressPlaceholders.questlinePercent(BOOK, data, TestQuests.id("other_line")));
    }

    @Test
    void completedQuestsWithRewardsAreClaimable() {
        PlayerQuestData data = new PlayerQuestData();
        complete(data, FIRST);
        assertEquals(1, ProgressPlaceholders.claimable(BOOK, data));
        data.getOrCreate(FIRST.id()).setClaimed(true);
        assertEquals(0, ProgressPlaceholders.claimable(BOOK, data));
    }

    @Test
    void tracksPinnedQuestsFirstThenStartedOnes() {
        PlayerQuestData data = new PlayerQuestData();
        assertNull(ProgressPlaceholders.tracked(BOOK, data));
        data.getOrCreate(OTHER.id()).setCount("a", 0);
        complete(data, FIRST);
        data.getOrCreate(SECOND.id()).setCount("a", 1);
        assertEquals(SECOND, ProgressPlaceholders.tracked(BOOK, data));
        data.pinned().add(OTHER.id());
        assertEquals(OTHER, ProgressPlaceholders.tracked(BOOK, data));
    }

    @Test
    void objectiveProgressSkipsOptionalObjectives() {
        PlayerQuestData data = new PlayerQuestData();
        data.getOrCreate(SECOND.id()).setCount("a", 2);
        data.getOrCreate(SECOND.id()).setCount("bonus", 1);
        assertEquals("1/2", ProgressPlaceholders.objectiveProgress(SECOND, data));
    }
}
