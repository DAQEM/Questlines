package com.daqem.questlines.integration.arc;

import com.daqem.arc.api.action.result.ActionResult;
import com.daqem.arc.api.definition.ArcField;
import com.daqem.arc.api.definition.ArcFields;
import com.daqem.arc.api.reward.AbstractReward;
import com.daqem.arc.api.reward.IRewardSerializer;
import com.daqem.arc.api.reward.IRewardType;
import com.daqem.arc.data.ActionData;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.engine.AdminChanges;
import com.google.gson.JsonObject;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.GsonHelper;

/**
 * Arc reward ({@code questlines:unlock_quest}) that makes a locked quest available to the player, bypassing its
 * {@code requires} list and conditions, like the {@code questlines:quest_unlock} quest reward. Quests that are
 * already unlocked are left alone.
 */
public class UnlockQuestReward extends AbstractReward {

    private final Identifier questId;

    public UnlockQuestReward(double chance, int priority, Identifier questId) {
        super(chance, priority);
        this.questId = questId;
    }

    public Identifier questId() {
        return questId;
    }

    @Override
    public ActionResult apply(ActionData actionData) {
        if (actionData.getPlayer().arc$getPlayer() instanceof ServerPlayer player) {
            AdminChanges.forceUnlock(player, questId);
        }
        return new ActionResult();
    }

    @Override
    public Component getDescription() {
        Quest quest = QuestBook.get().quest(questId);
        return getDescription(quest != null ? quest.title() : questId.toString());
    }

    @Override
    public IRewardType<?> getType() {
        return QuestlinesArc.UNLOCK_QUEST;
    }

    public static class Serializer implements IRewardSerializer<UnlockQuestReward> {
        @Override
        public void define(ArcFields<UnlockQuestReward> fields) {
            fields.field("quest", ArcField.Type.IDENTIFIER, reward -> reward.questId)
                    .keys("questlines.arc.field.quest", "questlines.arc.field.quest.description");
        }

        @Override
        public UnlockQuestReward fromJson(JsonObject jsonObject, double chance, int priority) {
            return new UnlockQuestReward(chance, priority, Identifier.parse(GsonHelper.getAsString(jsonObject, "quest")));
        }

        @Override
        public UnlockQuestReward fromNetwork(RegistryFriendlyByteBuf buf, double chance, int priority) {
            return new UnlockQuestReward(chance, priority, buf.readIdentifier());
        }

        @Override
        public void toNetwork(RegistryFriendlyByteBuf buf, UnlockQuestReward type) {
            IRewardSerializer.super.toNetwork(buf, type);
            buf.writeIdentifier(type.questId);
        }
    }
}
