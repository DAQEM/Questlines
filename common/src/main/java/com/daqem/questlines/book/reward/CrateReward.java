package com.daqem.questlines.book.reward;

import com.daqem.questlines.Questlines;
import com.daqem.questlines.config.QuestlinesServerConfig;
import com.daqem.questlines.engine.RewardInbox;
import com.daqem.questlines.item.RewardCrateItem;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import org.jetbrains.annotations.Nullable;

/**
 * Gives Reward Crates of a {@link RewardTable}, each holding one roll of the table that the player opens later.
 */
public class CrateReward extends Reward {

    public static final Identifier TYPE = Questlines.API.getId("crate");

    private final RewardTable table;
    private final int count;

    public CrateReward(@Nullable Component title, @Nullable ItemStackTemplate icon, RewardTable table, int count) {
        super(title, icon);
        this.table = table;
        this.count = Math.max(1, count);
    }

    public RewardTable table() {
        return table;
    }

    @Override
    public Identifier type() {
        return TYPE;
    }

    @Override
    public void grant(ServerPlayer player) {
        if (!QuestlinesServerConfig.CRATES_ENABLED.get()) {
            for (int i = 0; i < count; i++) {
                Reward rolled = table.roll(player.getRandom());
                if (rolled != null) {
                    rolled.grant(player);
                }
            }
            return;
        }
        int remaining = count;
        while (remaining > 0) {
            ItemStack stack = RewardCrateItem.create(table, 1);
            int size = Math.min(remaining, stack.getMaxStackSize());
            stack.setCount(size);
            remaining -= size;
            RewardInbox.give(player, stack);
        }
    }

    @Override
    protected Component describe() {
        return Questlines.API.translatable("reward.crate", count, table.title());
    }

    @Override
    protected @Nullable ItemStackTemplate defaultIcon() {
        return RewardCrateItem.template(table, 1);
    }

    @Override
    public int displayCount() {
        return count;
    }

    /** The crate item; with crates switched off the player gets the rolled rewards instead. */
    @Override
    public @Nullable ItemStackTemplate receivedItem() {
        return QuestlinesServerConfig.CRATES_ENABLED.get() ? RewardCrateItem.template(table, 1) : null;
    }
}
