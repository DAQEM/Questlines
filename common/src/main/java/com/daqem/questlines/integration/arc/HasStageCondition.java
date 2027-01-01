package com.daqem.questlines.integration.arc;

import com.daqem.arc.api.condition.AbstractCondition;
import com.daqem.arc.api.condition.IConditionSerializer;
import com.daqem.arc.api.condition.IConditionType;
import com.daqem.arc.data.ActionData;
import com.daqem.questlines.engine.Stages;
import com.google.gson.JsonObject;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.GsonHelper;

/**
 * Arc condition ({@code questlines:has_stage}): the player holds a Questlines stage, their own or a server stage.
 * Lets other Arc-based mods (ItemRestrictions, JobsPlus) gate on quest progress.
 */
public class HasStageCondition extends AbstractCondition {

    private final String stage;

    public HasStageCondition(boolean inverted, String stage) {
        super(inverted);
        this.stage = stage;
    }

    public String stage() {
        return stage;
    }

    @Override
    public boolean isMet(ActionData actionData) {
        return actionData.getPlayer().arc$getPlayer() instanceof ServerPlayer player && Stages.has(player, stage);
    }

    @Override
    public Component getDescription() {
        return getDescription(stage);
    }

    @Override
    public IConditionType<?> getType() {
        return QuestlinesArc.HAS_STAGE;
    }

    public static class Serializer implements IConditionSerializer<HasStageCondition> {
        @Override
        public HasStageCondition fromJson(Identifier location, JsonObject jsonObject, boolean inverted) {
            return new HasStageCondition(inverted, GsonHelper.getAsString(jsonObject, "stage"));
        }

        @Override
        public HasStageCondition fromNetwork(Identifier location, RegistryFriendlyByteBuf buf, boolean inverted) {
            return new HasStageCondition(inverted, buf.readUtf());
        }

        @Override
        public void toNetwork(RegistryFriendlyByteBuf buf, HasStageCondition type) {
            IConditionSerializer.super.toNetwork(buf, type);
            buf.writeUtf(type.stage);
        }
    }
}
