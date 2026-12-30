package com.daqem.questlines.book.reward;

import com.daqem.questlines.Questlines;
import com.daqem.questlines.book.objective.DisplayNames;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/**
 * Grants a vanilla or datapack advancement (or one specific criterion of it) to the player.
 */
public class AdvancementReward extends Reward {

    public static final Identifier TYPE = Identifier.fromNamespaceAndPath(Questlines.MOD_ID, "advancement");

    private final Identifier advancement;
    private final @Nullable String criterion;

    public AdvancementReward(@Nullable Component title, @Nullable ItemStackTemplate icon,
                             Identifier advancement, @Nullable String criterion) {
        super(title, icon);
        this.advancement = advancement;
        this.criterion = criterion;
    }

    public Identifier advancement() {
        return advancement;
    }

    public @Nullable String criterion() {
        return criterion;
    }

    @Override
    public Identifier type() {
        return TYPE;
    }

    @Override
    public void grant(ServerPlayer player) {
        AdvancementHolder holder = player.level().getServer().getAdvancements().get(advancement);
        if (holder == null) {
            return;
        }
        if (criterion != null) {
            player.getAdvancements().award(holder, criterion);
            return;
        }
        AdvancementProgress progress = player.getAdvancements().getOrStartProgress(holder);
        for (String remaining : progress.getRemainingCriteria()) {
            player.getAdvancements().award(holder, remaining);
        }
    }

    @Override
    protected Component describe() {
        return Questlines.API.translatable("reward.advancement", DisplayNames.advancement(advancement));
    }

    @Override
    protected @Nullable ItemStackTemplate defaultIcon() {
        return new ItemStackTemplate(Items.KNOWLEDGE_BOOK);
    }
}
