package com.daqem.questlines.book.reward;

import com.daqem.questlines.Questlines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/**
 * Gives experience points, or levels when {@code levels} is true.
 */
public class XpReward extends Reward {

    public static final Identifier TYPE = Identifier.fromNamespaceAndPath(Questlines.MOD_ID, "xp");

    private final int amount;
    private final boolean levels;

    public XpReward(@Nullable Component title, @Nullable ItemStackTemplate icon, int amount, boolean levels) {
        super(title, icon);
        this.amount = amount;
        this.levels = levels;
    }

    @Override
    public Identifier type() {
        return TYPE;
    }

    @Override
    public void grant(ServerPlayer player) {
        if (levels) {
            player.giveExperienceLevels(amount);
        } else {
            player.giveExperiencePoints(amount);
        }
    }

    @Override
    protected Component describe() {
        return Questlines.API.translatable(levels ? "reward.xp_levels" : "reward.xp", amount);
    }

    @Override
    protected @Nullable ItemStackTemplate defaultIcon() {
        return new ItemStackTemplate(Items.EXPERIENCE_BOTTLE);
    }

    @Override
    public int displayCount() {
        return amount;
    }
}
