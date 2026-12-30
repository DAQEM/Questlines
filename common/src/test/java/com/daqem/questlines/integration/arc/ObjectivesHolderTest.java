package com.daqem.questlines.integration.arc;

import com.daqem.arc.registry.ArcRegistry;
import com.google.gson.JsonObject;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.daqem.questlines.support.TestBuffers.buffer;
import static com.daqem.questlines.support.TestQuests.id;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link ObjectivesHolder}, the per-player holder of objective actions, and the {@link QuestCompleteAction} it can hold. */
class ObjectivesHolderTest {

    private static QuestCompleteAction action(String path) {
        return new QuestCompleteAction(id(path), QuestlinesArc.HOLDER_ID, QuestlinesArc.OBJECTIVES_HOLDER, List.of(), List.of());
    }

    @Test
    void theDefaultHolderUsesTheRegisteredId() {
        ObjectivesHolder holder = new ObjectivesHolder();
        assertEquals(Identifier.parse("questlines:objectives"), holder.getIdentifier());
        assertSame(QuestlinesArc.OBJECTIVES_HOLDER, holder.getType());
        assertEquals(QuestlinesArc.HOLDER_ID, ArcRegistry.ACTION_HOLDER.getKey(QuestlinesArc.OBJECTIVES_HOLDER));
    }

    @Test
    void holdsActionsUntilRebuilt() {
        ObjectivesHolder holder = new ObjectivesHolder();
        QuestCompleteAction first = action("first");
        QuestCompleteAction second = action("second");
        holder.addActions(List.of(first, second));
        assertEquals(2, holder.getActions().size());
        assertTrue(holder.getActions().containsAll(List.of(first, second)));

        holder.removeAction(first);
        assertEquals(List.of(second), holder.getActions());
        holder.clearActions();
        assertTrue(holder.getActions().isEmpty());
    }

    @Test
    void theSerializerKeepsTheHoldersLocation() {
        Identifier location = id("custom_holder");
        ObjectivesHolder.Serializer serializer = new ObjectivesHolder.Serializer();
        assertEquals(location, serializer.fromJson(new JsonObject(), location).getIdentifier());
        assertEquals(location, serializer.fromNetwork(buffer(), location).getIdentifier());
    }

    @Test
    void questCompleteActionKeepsItsParts() {
        QuestCompleteAction action = new QuestCompleteAction.Serializer().fromJson(id("on_done"), new JsonObject(),
                QuestlinesArc.HOLDER_ID, QuestlinesArc.OBJECTIVES_HOLDER, List.of(), List.of());
        assertEquals(id("on_done"), action.getIdentifier());
        assertEquals(QuestlinesArc.HOLDER_ID, action.getActionHolderLocation());
        assertSame(QuestlinesArc.OBJECTIVES_HOLDER, action.getActionHolderType());
        assertSame(QuestlinesArc.ON_QUEST_COMPLETE, action.getType());
        assertTrue(action.getRewards().isEmpty());

        QuestCompleteAction fromNetwork = new QuestCompleteAction.Serializer().fromNetwork(id("on_done"), buffer(),
                QuestlinesArc.HOLDER_ID, QuestlinesArc.OBJECTIVES_HOLDER, List.of(), List.of());
        assertEquals(action.getIdentifier(), fromNetwork.getIdentifier());
    }
}
