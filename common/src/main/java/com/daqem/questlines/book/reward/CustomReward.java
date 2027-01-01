package com.daqem.questlines.book.reward;

import com.daqem.questlines.Questlines;
import com.daqem.questlines.api.QuestlinesEvents;
import com.google.gson.JsonObject;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/**
 * Fires {@link QuestlinesEvents#CUSTOM_REWARD} so other mods or scripts can handle custom reward logic.
 */
public class CustomReward extends Reward {

    public static final Identifier TYPE = Identifier.fromNamespaceAndPath(Questlines.MOD_ID, "custom");

    private final Identifier rewardId;
    private final JsonObject data;

    public CustomReward(@Nullable Component title, @Nullable ItemStackTemplate icon, Identifier rewardId, JsonObject data) {
        super(title, icon);
        this.rewardId = rewardId;
        this.data = data.deepCopy();
    }

    public Identifier rewardId() {
        return rewardId;
    }

    public JsonObject data() {
        return data.deepCopy();
    }

    @Override
    public Identifier type() {
        return TYPE;
    }

    @Override
    public void grant(ServerPlayer player) {
        QuestlinesEvents.CUSTOM_REWARD.invoker().onCustomReward(player, rewardId, data.deepCopy());
    }

    @Override
    protected Component describe() {
        return Questlines.API.translatable("reward.custom");
    }

    @Override
    protected @Nullable ItemStackTemplate defaultIcon() {
        return new ItemStackTemplate(Items.NETHER_STAR);
    }
}
