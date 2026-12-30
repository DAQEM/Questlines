package com.daqem.questlines.book.reward;

import com.daqem.questlines.Questlines;
import com.daqem.questlines.engine.RewardInbox;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import org.jetbrains.annotations.Nullable;

/**
 * Gives an item stack. Items that do not fit are dropped at the player's feet.
 */
public class ItemReward extends Reward {

    public static final Identifier TYPE = Identifier.fromNamespaceAndPath(Questlines.MOD_ID, "item");

    private final ItemStackTemplate item;
    private final int count;

    public ItemReward(@Nullable Component title, @Nullable ItemStackTemplate icon, ItemStackTemplate item, int count) {
        super(title, icon);
        this.item = item;
        this.count = Math.max(1, count);
    }

    @Override
    public Identifier type() {
        return TYPE;
    }

    @Override
    public void grant(ServerPlayer player) {
        int remaining = count;
        while (remaining > 0) {
            ItemStack stack = item.apply(1, DataComponentPatch.EMPTY);
            if (stack.isEmpty()) {
                return;
            }
            int size = Math.min(remaining, stack.getMaxStackSize());
            stack.setCount(size);
            remaining -= size;
            RewardInbox.give(player, stack);
        }
    }

    @Override
    protected Component describe() {
        ItemStack stack = item.create();
        return Questlines.API.translatable("reward.item", count, stack.getHoverName());
    }

    @Override
    protected @Nullable ItemStackTemplate defaultIcon() {
        return item.withCount(1);
    }

    @Override
    public int displayCount() {
        return count;
    }

    @Override
    public ItemStackTemplate receivedItem() {
        return item.withCount(1);
    }
}
