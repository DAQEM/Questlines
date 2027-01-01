package com.daqem.questlines.integration.arc;

import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static com.daqem.questlines.support.TestQuests.book;
import static com.daqem.questlines.support.TestQuests.id;
import static com.daqem.questlines.support.TestQuests.quest;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CompleteObjectiveRewardTest {

    private final QuestBook previous = QuestBook.get();
    private final CompleteObjectiveReward.Serializer serializer = new CompleteObjectiveReward.Serializer();

    @AfterEach
    void restoreBook() {
        QuestBook.set(previous);
    }

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    private static Object[] args(Component description) {
        return ((TranslatableContents) description.getContents()).getArgs();
    }

    @Test
    void readsTheQuestObjectiveAndAmount() {
        CompleteObjectiveReward reward = serializer.fromJson(json("{\"quest\":\"test:q\",\"objective\":\"logs\",\"amount\":4}"), 0.5, 3);
        CompleteObjectiveReward copy = ArcRewardNetwork.roundTrip(serializer, reward);
        assertArrayEquals(ArcRewardNetwork.write(serializer, new CompleteObjectiveReward(0.5, 3, id("q"), "logs", 4)),
                ArcRewardNetwork.write(serializer, copy));
        assertSame(QuestlinesArc.COMPLETE_OBJECTIVE, reward.getType());
    }

    @Test
    void completesTheWholeObjectiveWithoutAnAmount() {
        CompleteObjectiveReward reward = serializer.fromJson(json("{\"quest\":\"test:q\",\"objective\":\"logs\"}"), 1, 0);
        assertArrayEquals(ArcRewardNetwork.write(serializer, new CompleteObjectiveReward(1, 0, id("q"), "logs", 0)),
                ArcRewardNetwork.write(serializer, reward));
    }

    @Test
    void needsAQuestAndAnObjective() {
        assertThrows(RuntimeException.class, () -> serializer.fromJson(json("{\"objective\":\"logs\"}"), 1, 0));
        assertThrows(RuntimeException.class, () -> serializer.fromJson(json("{\"quest\":\"test:q\"}"), 1, 0));
    }

    @Test
    void describesTheQuestAndObjectiveByTheirIdsWhenTheBookLacksThem() {
        QuestBook.set(QuestBook.EMPTY);
        Object[] args = args(new CompleteObjectiveReward(1, 0, id("q"), "logs", 0).getDescription());
        assertEquals("test:q", args[0]);
        assertEquals("logs", args[1]);
    }

    @Test
    void describesTheQuestAndObjectiveByTheirTitles() {
        Quest quest = quest("q").objective("logs", 8, false).build();
        QuestBook.set(book(quest));
        Object[] args = args(new CompleteObjectiveReward(1, 0, id("q"), "logs", 0).getDescription());
        assertEquals(quest.title(), args[0]);
        assertEquals(quest.objective("logs").displayText(), args[1]);

        Object[] unknownObjective = args(new CompleteObjectiveReward(1, 0, id("q"), "stone", 0).getDescription());
        assertEquals(quest.title(), unknownObjective[0]);
        assertEquals("stone", unknownObjective[1]);
        assertFalse(args[1] instanceof String);
    }
}
