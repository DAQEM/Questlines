package com.daqem.questlines.engine;

import com.daqem.questlines.Questlines;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.config.QuestlinesServerConfig;
import com.daqem.questlines.network.ClientboundNotifyPacket;
import com.daqem.questlines.progress.PlayerQuestData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** The reward inbox: reward items that did not fit in a player's inventory, kept until the player claims them. */
public final class RewardInbox {

    private RewardInbox() {
    }

    /**
     * Inserts {@code stack} into the player's inventory; any remainder that does not fit is stored in the player's
     * reward inbox instead of dropping on the floor. When the server config turns the reward inbox off
     * ({@code use_reward_inbox}), the remainder drops at the player's feet instead.
     *
     * @return whether any items overflowed into the inbox
     */
    public static boolean give(ServerPlayer player, ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        if (!QuestlinesServerConfig.USE_REWARD_INBOX.get()) {
            player.getInventory().placeItemBackInInventory(stack, Prediction.SERVER_ONLY);
            return false;
        }
        ItemStack remaining = insert(player, stack);
        if (!remaining.isEmpty()) {
            QuestEngine.data(player).inbox().add(ItemStackTemplate.fromNonEmptyStack(remaining));
            return true;
        }
        return false;
    }

    /** Puts as much of the stack in the player's inventory as fits, and returns the rest. */
    private static ItemStack insert(ServerPlayer player, ItemStack stack) {
        Inventory inv = player.getInventory();
        while (!stack.isEmpty()) {
            int slot = inv.getSlotWithRemainingSpace(stack);
            if (slot == -1) {
                slot = inv.getFreeSlot();
            }
            if (slot == -1) {
                return stack;
            }
            int space = stack.getMaxStackSize() - inv.getItem(slot).getCount();
            if (inv.add(slot, stack.split(space)) && player.connection != null) {
                player.connection.send(inv.createInventoryUpdatePacket(slot));
            }
        }
        return ItemStack.EMPTY;
    }

    /** Moves as many items as fit from the player's reward inbox into their inventory. Returns the items delivered. */
    public static int claim(ServerPlayer player) {
        PlayerQuestData data = QuestEngine.data(player);
        List<ItemStackTemplate> inbox = data.inbox();
        if (inbox.isEmpty()) {
            return 0;
        }
        List<ItemStackTemplate> leftover = new ArrayList<>();
        int delivered = 0;
        for (ItemStackTemplate template : inbox) {
            ItemStack stack = template.create();
            int initial = stack.getCount();
            ItemStack remaining = insert(player, stack);
            delivered += initial - remaining.getCount();
            if (!remaining.isEmpty()) {
                leftover.add(ItemStackTemplate.fromNonEmptyStack(remaining));
            }
        }
        if (delivered > 0) {
            inbox.clear();
            inbox.addAll(leftover);
            QuestUpdate update = QuestUpdate.resendBook(player, QuestBook.get(), data);
            update.notify(new ClientboundNotifyPacket(
                    Questlines.API.getId("inbox"),
                    ClientboundNotifyPacket.Kind.CLAIMED,
                    Questlines.API.translatable("screen.inbox"),
                    Optional.empty()));
            update.finish();
        }
        return delivered;
    }
}
