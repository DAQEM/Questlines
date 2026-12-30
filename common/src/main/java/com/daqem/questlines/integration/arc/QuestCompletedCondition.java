package com.daqem.questlines.integration.arc;

import com.daqem.arc.api.condition.IConditionType;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.engine.QuestEngine;
import com.daqem.questlines.engine.QuestStates;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/**
 * Arc condition ({@code questlines:quest_completed}) that checks whether the player has completed a quest.
 */
public class QuestCompletedCondition extends QuestCondition {

    public QuestCompletedCondition(boolean inverted, Identifier questId) {
        super(inverted, questId);
    }

    @Override
    protected boolean isMetOnServer(ServerPlayer player) {
        Identifier canonical = QuestBook.get().resolveQuestId(questId());
        return QuestStates.isCompleted(QuestEngine.data(player), canonical);
    }

    @Override
    protected boolean isMetOnClient() {
        return QuestlinesArcClientAccess.get().isQuestCompleted(questId());
    }

    @Override
    public IConditionType<?> getType() {
        return QuestlinesArc.QUEST_COMPLETED;
    }

    public static class Serializer extends QuestSerializer<QuestCompletedCondition> {
        public Serializer() {
            super(QuestCompletedCondition::new);
        }
    }
}
