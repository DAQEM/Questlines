package com.daqem.questlines.book.reward;

import com.daqem.questlines.Questlines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/**
 * Rolls a weighted {@link RewardTable} one or more times when claimed.
 */
public class RandomReward extends Reward {

    public static final Identifier TYPE = Identifier.fromNamespaceAndPath(Questlines.MOD_ID, "random");

    private final RewardTable table;
    private final int rolls;
    private final boolean hidePreview;

    public RandomReward(@Nullable Component title, @Nullable ItemStackTemplate icon, RewardTable table, int rolls, boolean hidePreview) {
        super(title, icon);
        this.table = table;
        this.rolls = Math.max(1, rolls);
        this.hidePreview = hidePreview || table.hidePreview();
    }

    public RewardTable table() {
        return table;
    }

    public int rolls() {
        return rolls;
    }

    public boolean hidePreview() {
        return hidePreview;
    }

    @Override
    public Identifier type() {
        return TYPE;
    }

    @Override
    public void grant(ServerPlayer player) {
        for (int i = 0; i < rolls; i++) {
            Reward rolled = table.roll(player.getRandom());
            if (rolled != null) {
                rolled.grant(player);
            }
        }
    }

    @Override
    protected Component describe() {
        return rolls == 1
                ? Questlines.API.translatable("reward.random", table.title())
                : Questlines.API.translatable("reward.random.rolls", rolls, table.title());
    }

    @Override
    protected @Nullable ItemStackTemplate defaultIcon() {
        return table.icon() != null ? table.icon() : new ItemStackTemplate(Items.CHEST);
    }

    @Override
    public int displayCount() {
        return rolls;
    }
}
