package com.daqem.questlines.integration.arc;

import com.daqem.arc.api.action.result.ActionResult;
import com.daqem.arc.api.reward.AbstractReward;
import com.daqem.arc.api.reward.IRewardSerializer;
import com.daqem.arc.api.reward.IRewardType;
import com.daqem.arc.data.ActionData;
import com.daqem.questlines.engine.Stages;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.GsonHelper;

/**
 * Arc reward ({@code questlines:grant_stage}): adds a Questlines stage to the player, or removes it with
 * {@code "remove": true}.
 */
public class GrantStageReward extends AbstractReward {

    private final String stage;
    private final boolean remove;
    private final boolean team;

    public GrantStageReward(double chance, int priority, String stage, boolean remove) {
        this(chance, priority, stage, remove, false);
    }

    public GrantStageReward(double chance, int priority, String stage, boolean remove, boolean team) {
        super(chance, priority);
        this.stage = stage;
        this.remove = remove;
        this.team = team;
    }

    @Override
    public ActionResult apply(ActionData actionData) {
        if (actionData.getPlayer().arc$getPlayer() instanceof ServerPlayer player) {
            if (team) {
                Stages.setTeam(player, stage, !remove);
            } else {
                Stages.set(player, stage, !remove);
            }
        }
        return new ActionResult();
    }

    @Override
    public Component getDescription() {
        return getDescription(stage);
    }

    @Override
    public IRewardType<?> getType() {
        return QuestlinesArc.GRANT_STAGE;
    }

    public static class Serializer implements IRewardSerializer<GrantStageReward> {
        @Override
        public GrantStageReward fromJson(JsonObject jsonObject, double chance, int priority) {
            String stage = GsonHelper.getAsString(jsonObject, "stage");
            if (!Stages.isValid(stage)) {
                throw new JsonParseException("Invalid stage '" + stage + "'");
            }
            return new GrantStageReward(chance, priority, stage, GsonHelper.getAsBoolean(jsonObject, "remove", false),
                    GsonHelper.getAsBoolean(jsonObject, "team", false));
        }

        @Override
        public GrantStageReward fromNetwork(RegistryFriendlyByteBuf buf, double chance, int priority) {
            return new GrantStageReward(chance, priority, buf.readUtf(), buf.readBoolean(), buf.readBoolean());
        }

        @Override
        public void toNetwork(RegistryFriendlyByteBuf buf, GrantStageReward type) {
            IRewardSerializer.super.toNetwork(buf, type);
            buf.writeUtf(type.stage);
            buf.writeBoolean(type.remove);
            buf.writeBoolean(type.team);
        }
    }
}
