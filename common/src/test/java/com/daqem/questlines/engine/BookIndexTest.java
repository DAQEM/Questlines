package com.daqem.questlines.engine;

import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.QuestTiming;
import com.daqem.questlines.book.objective.ComponentMatch;
import com.daqem.questlines.book.objective.CountMode;
import com.daqem.questlines.book.objective.EventObjective;
import com.daqem.questlines.book.objective.ObjectiveProperties;
import com.daqem.questlines.book.objective.StateTrigger;
import com.daqem.questlines.integration.arc.ItemComponentsCondition;
import com.daqem.questlines.integration.arc.QuestCompleteAction;
import com.daqem.questlines.integration.arc.QuestlinesArc;
import com.daqem.questlines.support.TestQuests.TestStateObjective;
import com.google.gson.JsonObject;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStackTemplate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static com.daqem.questlines.support.TestQuests.book;
import static com.daqem.questlines.support.TestQuests.id;
import static com.daqem.questlines.support.TestQuests.quest;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BookIndexTest {

    @AfterEach
    void clearIndex() {
        BookIndex.clear();
    }

    private static EventObjective eventObjective(String id) {
        return new EventObjective(new ObjectiveProperties(id, 1, false, null, null), id("event"), CountMode.OCCURRENCES,
                Component.literal(id), (ItemStackTemplate) null, null);
    }

    private static QuestCompleteAction action() {
        return new QuestCompleteAction(id("fail_action"), QuestlinesArc.HOLDER_ID, QuestlinesArc.OBJECTIVES_HOLDER, List.of(), List.of());
    }

    @Test
    void collectsStateTriggersAndFallsBackToThePoll() {
        Quest inventory = quest("inventory").objective(new TestStateObjective("have", 1, true, StateTrigger.INVENTORY, StateTrigger.STAGE))
                .objective("kill", 1, false).build();
        Quest polled = quest("polled").objective(new TestStateObjective("where", 1, true)).build();
        Quest events = quest("events").objective("kill", 1, false).build();
        BookIndex index = BookIndex.of(book(inventory, polled, events));

        assertEquals(Set.of(StateTrigger.INVENTORY, StateTrigger.STAGE), index.triggers().get(inventory.id()));
        assertEquals(Set.of(StateTrigger.POLL), index.triggers().get(polled.id()),
                "A state objective without triggers is re-checked on the poll");
        assertFalse(index.triggers().containsKey(events.id()), "Quests without state objectives have no triggers");
    }

    @Test
    void listsTimedScannedAndHolderQuestsInBookOrder() {
        Quest plain = quest("plain").objective("o", 1, false).build();
        Quest timed = quest("timed").timing(new QuestTiming(QuestTiming.Repeat.DAILY, 0, 0, 0)).build();
        Quest conditioned = quest("conditioned")
                .conditions(new ItemComponentsCondition(false, new JsonObject(), ComponentMatch.NONE)).build();
        Quest state = quest("state").objective(new TestStateObjective("s", 1, true, StateTrigger.LOCATION)).build();
        Quest event = quest("event").objective(eventObjective("e")).build();
        Quest failsOnAction = quest("fails").timing(new QuestTiming(QuestTiming.Repeat.NONE, 0, null, 0, 0, 0, 0, null, 0,
                Set.of(), List.of(action()))).build();
        QuestBook book = book(plain, timed, conditioned, state, event, failsOnAction);
        BookIndex index = BookIndex.of(book);

        assertSame(book, index.book());
        assertEquals(List.of(timed, failsOnAction), index.timed());
        assertEquals(List.of(conditioned, state), index.scanned());
        assertEquals(List.of(event, failsOnAction), index.holder(),
                "Event objectives and fail_on actions are what the objectives holder carries");
    }

    @Test
    void reusesTheIndexUntilTheBookChangesOrItIsCleared() {
        QuestBook first = book(quest("a").build());
        BookIndex index = BookIndex.of(first);
        assertSame(index, BookIndex.of(first));

        QuestBook second = book(quest("a").build());
        BookIndex rebuilt = BookIndex.of(second);
        assertNotSame(index, rebuilt);
        assertSame(second, rebuilt.book());

        BookIndex.clear();
        BookIndex afterClear = BookIndex.of(second);
        assertNotSame(rebuilt, afterClear);
        assertTrue(afterClear.triggers().isEmpty());
    }
}
