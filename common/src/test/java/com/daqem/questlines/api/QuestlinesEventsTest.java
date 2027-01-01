package com.daqem.questlines.api;

import com.daqem.knot.events.EventResult;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.parse.ObjectiveTypes;
import com.daqem.questlines.book.parse.RewardTypes;
import com.daqem.questlines.book.parse.Definitions;
import com.daqem.questlines.support.TestQuests;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuestlinesEventsTest {

    @Test
    void bookReloadedEventFiresListeners() {
        AtomicInteger seenQuests = new AtomicInteger(-1);
        QuestlinesEvents.BookReloaded listener = book -> seenQuests.set(book.quests().size());
        QuestlinesEvents.BOOK_RELOADED.register(listener);
        try {
            QuestBook book = TestQuests.book(TestQuests.quest("a").build(), TestQuests.quest("b").build());
            QuestlinesEvents.BOOK_RELOADED.invoker().onBookReloaded(book);
            assertEquals(2, seenQuests.get());
        } finally {
            QuestlinesEvents.BOOK_RELOADED.unregister(listener);
        }
    }

    @Test
    void cancellableEventsInterruptWhenReturningFalse() {
        Quest quest = TestQuests.quest("a").objective("o", 1, false).build();
        QuestlinesEvents.QuestCompleting blocker = (player, q) -> EventResult.INTERRUPT_FALSE;
        QuestlinesEvents.QUEST_COMPLETING.register(blocker);
        try {
            EventResult result = QuestlinesEvents.QUEST_COMPLETING.invoker().onQuestCompleting(null, quest);
            assertTrue(result.cancelsEvent());
        } finally {
            QuestlinesEvents.QUEST_COMPLETING.unregister(blocker);
        }
    }

    @Test
    void apiRegistersCustomObjectiveAndRewardTypesWithTheirFields() {
        QuestlinesApi.registerObjectiveType("test_api:custom_obj", EditableType.of("block:block"),
                (ctx, json, props) -> new TestQuests.TestObjective(props));
        QuestlinesApi.registerRewardType("test_api:custom_rew", EditableType.of("amount:positive"),
                (ctx, json, title, icon) -> new TestQuests.TestReward());
        QuestlinesApi.registerDecorationType("test_api:sticker", EditableType.of("text position"));

        JsonObject catalog = Definitions.catalog();
        JsonObject objective = catalog.getAsJsonObject("OBJECTIVE").getAsJsonObject("test_api:custom_obj");
        assertEquals("block", objective.getAsJsonObject("block").get("x-picker").getAsString());
        assertTrue(objective.has("count"), "The fields every objective has are added");
        JsonObject reward = catalog.getAsJsonObject("REWARD").getAsJsonObject("test_api:custom_rew");
        assertTrue(reward.has("amount") && reward.has("reward_scope"), reward::toString);
        assertTrue(catalog.getAsJsonObject("DECORATION").has("test_api:sticker"));
        assertNotNull(ObjectiveTypes.get("test_api:custom_obj"));
        assertNotNull(RewardTypes.get("test_api:custom_rew"));
    }

    @Test
    void aTypeNameCanOnlyBeRegisteredOnce() {
        IllegalStateException builtIn = assertThrows(IllegalStateException.class, () -> QuestlinesApi.registerRewardType("item",
                EditableType.EMPTY, (ctx, json, title, icon) -> new TestQuests.TestReward()));
        assertEquals("The reward type 'item' is already registered", builtIn.getMessage());
        assertThrows(IllegalStateException.class, () -> QuestlinesApi.registerObjectiveType("jump", EditableType.EMPTY,
                (ctx, json, props) -> new TestQuests.TestObjective(props)));
        assertThrows(IllegalStateException.class, () -> QuestlinesApi.registerDecorationType("label", EditableType.EMPTY));
        assertThrows(IllegalStateException.class, () -> QuestlinesApi.registerTeamProvider("Party", player -> null));
        assertThrows(IllegalArgumentException.class, () -> QuestlinesApi.registerObjectiveType("MyMod:Thing", EditableType.EMPTY,
                (ctx, json, props) -> new TestQuests.TestObjective(props)));
    }
}
