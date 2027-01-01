package com.daqem.questlines.integration.arc;

import com.daqem.arc.api.action.result.ActionResult;
import com.daqem.arc.api.reward.AbstractReward;
import com.daqem.arc.api.reward.IRewardSerializer;
import com.daqem.arc.api.reward.IRewardType;
import com.daqem.arc.data.ActionData;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.objective.Objective;
import com.daqem.questlines.engine.QuestEngine;
import com.daqem.questlines.engine.AdminChanges;
import com.google.gson.JsonObject;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.GsonHelper;

/**
 * Arc reward ({@code questlines:complete_objective}) that completes (or advances by {@code amount}) a quest objective.
 */
public class CompleteObjectiveReward extends AbstractReward {

    private final Identifier questId;
    private final String objectiveId;
    private final int amount;

    public CompleteObjectiveReward(double chance, int priority, Identifier questId, String objectiveId, int amount) {
        super(chance, priority);
        this.questId = questId;
        this.objectiveId = objectiveId;
        this.amount = amount;
    }

    @Override
    public ActionResult apply(ActionData actionData) {
        if (actionData.getPlayer().arc$getPlayer() instanceof ServerPlayer player) {
            Quest quest = QuestBook.get().quest(questId);
            if (quest != null) {
                Objective objective = quest.objective(objectiveId);
                if (objective != null) {
                    if (amount > 0) {
                        QuestEngine.addProgress(player, quest.id(), objective.id(), amount);
                    } else {
                        AdminChanges.setProgress(player, quest.id(), objective.id(), objective.count());
                    }
                }
            }
        }
        return new ActionResult();
    }

    @Override
    public Component getDescription() {
        Quest quest = QuestBook.get().quest(questId);
        Object questLabel = quest != null ? quest.title() : questId.toString();
        Objective objective = quest != null ? quest.objective(objectiveId) : null;
        Object objectiveLabel = objective != null ? objective.displayText() : objectiveId;
        return getDescription(questLabel, objectiveLabel);
    }

    @Override
    public IRewardType<?> getType() {
        return QuestlinesArc.COMPLETE_OBJECTIVE;
    }

    public static class Serializer implements IRewardSerializer<CompleteObjectiveReward> {
        @Override
        public CompleteObjectiveReward fromJson(JsonObject jsonObject, double chance, int priority) {
            return new CompleteObjectiveReward(
                    chance,
                    priority,
                    Identifier.parse(GsonHelper.getAsString(jsonObject, "quest")),
                    GsonHelper.getAsString(jsonObject, "objective"),
                    GsonHelper.getAsInt(jsonObject, "amount", 0));
        }

        @Override
        public CompleteObjectiveReward fromNetwork(RegistryFriendlyByteBuf buf, double chance, int priority) {
            return new CompleteObjectiveReward(chance, priority, buf.readIdentifier(), buf.readUtf(), buf.readVarInt());
        }

        @Override
        public void toNetwork(RegistryFriendlyByteBuf buf, CompleteObjectiveReward type) {
            IRewardSerializer.super.toNetwork(buf, type);
            buf.writeIdentifier(type.questId);
            buf.writeUtf(type.objectiveId);
            buf.writeVarInt(type.amount);
        }
    }
}
