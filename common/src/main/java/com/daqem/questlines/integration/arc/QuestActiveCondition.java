package com.daqem.questlines.integration.arc;

import com.daqem.arc.api.condition.IConditionType;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.engine.QuestEngine;
import com.daqem.questlines.engine.QuestStates;
import com.daqem.questlines.progress.QuestState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/**
 * Arc condition ({@code questlines:quest_active}) that checks whether a quest is currently {@link QuestState#ACTIVE}.
 */
public class QuestActiveCondition extends QuestCondition {

    public QuestActiveCondition(boolean inverted, Identifier questId) {
        super(inverted, questId);
    }

    @Override
    protected boolean isMetOnServer(ServerPlayer player) {
        QuestBook book = QuestBook.get();
        Quest quest = book.quest(questId());
        return quest != null && QuestStates.state(book, QuestEngine.data(player), quest) == QuestState.ACTIVE;
    }

    @Override
    protected boolean isMetOnClient() {
        return QuestlinesArcClientAccess.get().isQuestActive(questId());
    }

    @Override
    public IConditionType<?> getType() {
        return QuestlinesArc.QUEST_ACTIVE;
    }

    public static class Serializer extends QuestSerializer<QuestActiveCondition> {
        public Serializer() {
            super(QuestActiveCondition::new);
        }
    }
}
