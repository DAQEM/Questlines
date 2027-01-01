package com.daqem.questlines.integration.arc;

import com.daqem.arc.api.action.AbstractAction;
import com.daqem.arc.api.action.IActionSerializer;
import com.daqem.arc.api.action.IActionType;
import com.daqem.arc.api.action.holder.IActionHolderType;
import com.daqem.arc.api.condition.ICondition;
import com.daqem.arc.api.reward.IReward;
import com.google.gson.JsonObject;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;

import java.util.List;

/**
 * Arc action fired whenever a player completes a quest ({@code questlines:on_quest_complete}).
 */
public class QuestCompleteAction extends AbstractAction {

    public QuestCompleteAction(Identifier location, Identifier actionHolderLocation,
                               IActionHolderType<?> actionHolderType, List<IReward> rewards, List<ICondition> conditions) {
        super(location, actionHolderLocation, actionHolderType, rewards, conditions);
    }

    @Override
    public IActionType<?> getType() {
        return QuestlinesArc.ON_QUEST_COMPLETE;
    }

    public static class Serializer implements IActionSerializer<QuestCompleteAction> {
        @Override
        public QuestCompleteAction fromJson(Identifier location, JsonObject jsonObject,
                                            Identifier actionHolderLocation, IActionHolderType<?> actionHolderType,
                                            List<IReward> rewards, List<ICondition> conditions) {
            return new QuestCompleteAction(location, actionHolderLocation, actionHolderType, rewards, conditions);
        }

        @Override
        public QuestCompleteAction fromNetwork(Identifier location, RegistryFriendlyByteBuf friendlyByteBuf,
                                               Identifier actionHolderLocation, IActionHolderType<?> actionHolderType,
                                               List<IReward> rewards, List<ICondition> conditions) {
            return new QuestCompleteAction(location, actionHolderLocation, actionHolderType, rewards, conditions);
        }

        @Override
        public void toNetwork(RegistryFriendlyByteBuf friendlyByteBuf, QuestCompleteAction type) {
            IActionSerializer.super.toNetwork(friendlyByteBuf, type);
        }
    }
}
