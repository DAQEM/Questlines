package com.daqem.questlines.integration.arc;

import com.daqem.arc.api.action.result.ActionResult;
import com.daqem.arc.api.reward.AbstractReward;
import com.daqem.arc.api.reward.IRewardSerializer;
import com.daqem.arc.api.reward.IRewardType;
import com.daqem.arc.data.ActionData;
import com.daqem.questlines.engine.QuestEngine;
import com.google.gson.JsonObject;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.GsonHelper;

/**
 * Arc reward used internally by Arc actions in a quest's {@code fail_on}: fails the quest if it is active.
 */
public class FailQuestReward extends AbstractReward {

    private final Identifier quest;

    public FailQuestReward(double chance, int priority, Identifier quest) {
        super(chance, priority);
        this.quest = quest;
    }

    @Override
    public IRewardType<?> getType() {
        return QuestlinesArc.FAIL_QUEST;
    }

    @Override
    public ActionResult apply(ActionData actionData) {
        if (actionData.getPlayer().arc$getPlayer() instanceof ServerPlayer player) {
            QuestEngine.failByAction(player, quest);
        }
        return new ActionResult();
    }

    public static class Serializer implements IRewardSerializer<FailQuestReward> {

        @Override
        public FailQuestReward fromJson(JsonObject jsonObject, double chance, int priority) {
            return new FailQuestReward(chance, priority, Identifier.parse(GsonHelper.getAsString(jsonObject, "quest")));
        }

        @Override
        public FailQuestReward fromNetwork(RegistryFriendlyByteBuf buf, double chance, int priority) {
            return new FailQuestReward(chance, priority, buf.readIdentifier());
        }

        @Override
        public void toNetwork(RegistryFriendlyByteBuf buf, FailQuestReward reward) {
            IRewardSerializer.super.toNetwork(buf, reward);
            buf.writeIdentifier(reward.quest);
        }
    }
}
