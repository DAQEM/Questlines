package com.daqem.questlines.integration.arc;

import com.daqem.arc.data.ActionData;
import com.daqem.arc.api.action.data.IActionDataType;
import com.daqem.arc.api.action.result.ActionResult;
import com.daqem.arc.api.reward.AbstractReward;
import com.daqem.arc.api.reward.IRewardSerializer;
import com.daqem.arc.api.reward.IRewardType;
import com.daqem.questlines.book.objective.CountMode;
import com.daqem.questlines.engine.QuestEngine;
import com.google.gson.JsonObject;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Arc reward used internally by event objectives: advances one objective of one quest.
 */
public class ObjectiveProgressReward extends AbstractReward {

    private static final double CM_PER_BLOCK = 100.0;
    private static final Map<UUID, Map<ObjectiveKey, Double>> LAST_DISTANCE_CM = new HashMap<>();

    private final Identifier quest;
    private final String objective;
    private final CountMode countMode;

    private record ObjectiveKey(Identifier quest, String objective) {
    }

    public ObjectiveProgressReward(double chance, int priority, Identifier quest, String objective, CountMode countMode) {
        super(chance, priority);
        this.quest = quest;
        this.objective = objective;
        this.countMode = countMode;
    }

    public static void clearPlayer(UUID player) {
        LAST_DISTANCE_CM.remove(player);
    }

    public static void clearQuest(UUID player, Identifier quest) {
        Map<ObjectiveKey, Double> map = LAST_DISTANCE_CM.get(player);
        if (map != null) {
            map.keySet().removeIf(key -> key.quest().equals(quest));
        }
    }

    public static void clearAll() {
        LAST_DISTANCE_CM.clear();
    }

    @Override
    public IRewardType<?> getType() {
        return QuestlinesArc.OBJECTIVE_PROGRESS;
    }

    @Override
    public ActionResult apply(ActionData actionData) {
        if (actionData.getPlayer().arc$getPlayer() instanceof ServerPlayer player) {
            int amount = switch (countMode) {
                case OCCURRENCES -> 1;
                case ITEM_COUNT -> {
                    ItemStack stack = actionData.getData(IActionDataType.ITEM_STACK);
                    yield stack != null && !stack.isEmpty() ? stack.getCount() : 1;
                }
                case DISTANCE -> distanceBlocks(player.getUUID(), actionData.getData(IActionDataType.DISTANCE_IN_CM));
            };
            if (amount > 0) {
                QuestEngine.addProgress(player, quest, objective, amount);
            }
        }
        return new ActionResult();
    }

    /** Whole blocks travelled since the last counted distance, from the player's cumulative distance in cm. */
    int distanceBlocks(UUID player, Double totalCm) {
        if (totalCm == null || totalCm < 0) {
            return 0;
        }
        Map<ObjectiveKey, Double> playerDistances = LAST_DISTANCE_CM.computeIfAbsent(player, id -> new HashMap<>());
        ObjectiveKey key = new ObjectiveKey(quest, objective);
        Double previous = playerDistances.get(key);
        if (previous == null) {
            // Establish the baseline from this player's cumulative distance so movement before the quest unlocked
            // does not immediately count toward it.
            playerDistances.put(key, totalCm);
            return 0;
        }
        if (totalCm < previous) {
            previous = 0.0;
        }
        int blocks = (int) ((totalCm - previous) / CM_PER_BLOCK);
        if (blocks > 0) {
            playerDistances.put(key, previous + blocks * CM_PER_BLOCK);
        }
        return blocks;
    }

    public static class Serializer implements IRewardSerializer<ObjectiveProgressReward> {

        @Override
        public ObjectiveProgressReward fromJson(JsonObject jsonObject, double chance, int priority) {
            return new ObjectiveProgressReward(chance, priority,
                    Identifier.parse(GsonHelper.getAsString(jsonObject, "quest")),
                    GsonHelper.getAsString(jsonObject, "objective"),
                    CountMode.parse(GsonHelper.getAsString(jsonObject, "count_mode", "occurrences")));
        }

        @Override
        public ObjectiveProgressReward fromNetwork(RegistryFriendlyByteBuf buf, double chance, int priority) {
            return new ObjectiveProgressReward(chance, priority, buf.readIdentifier(), buf.readUtf(), buf.readEnum(CountMode.class));
        }

        @Override
        public void toNetwork(RegistryFriendlyByteBuf buf, ObjectiveProgressReward reward) {
            IRewardSerializer.super.toNetwork(buf, reward);
            buf.writeIdentifier(reward.quest);
            buf.writeUtf(reward.objective);
            buf.writeEnum(reward.countMode);
        }
    }
}
