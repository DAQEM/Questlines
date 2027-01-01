package com.daqem.questlines.book.objective;

import com.daqem.questlines.Questlines;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.progress.PlayerQuestData;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Have a number of items in the inventory. With {@code consume} the items are handed in from the quest book instead.
 */
public class HaveItemObjective extends Objective {

    public static final Identifier TYPE = Identifier.fromNamespaceAndPath(Questlines.MOD_ID, "have_item");

    private final ItemMatcher item;
    private final boolean consume;

    public HaveItemObjective(ObjectiveProperties properties, ItemMatcher item, boolean consume) {
        super(properties);
        this.item = item;
        this.consume = consume;
    }

    public ItemMatcher item() {
        return item;
    }

    public boolean consume() {
        return consume;
    }

    @Override
    public Identifier type() {
        return TYPE;
    }

    @Override
    public Set<StateTrigger> triggers() {
        return EnumSet.of(StateTrigger.INVENTORY);
    }

    @Override
    public ObjectiveKind kind() {
        return consume ? ObjectiveKind.HAND_IN : ObjectiveKind.STATE;
    }

    @Override
    protected Component describe() {
        return Questlines.API.translatable(consume ? "objective.submit_item" : "objective.have_item", count, item.name());
    }

    @Override
    protected @Nullable ItemStackTemplate defaultIcon() {
        return item.icon();
    }

    @Override
    protected List<ItemStackTemplate> defaultIcons() {
        return item.icons(MAX_ICONS);
    }

    @Override
    public int evaluate(ServerPlayer player, QuestBook book, PlayerQuestData data) {
        return consume ? -1 : Math.min(count, countIn(player.getInventory()));
    }

    @Override
    public boolean sticky() {
        return false;
    }

    @Override
    public boolean acceptsHandIn(HandIn resource) {
        return consume && resource instanceof HandIn.Items(ItemStack stack) && item.matches(stack);
    }

    @Override
    public int peekSubmit(ServerPlayer player, int missing) {
        return Math.min(missing, countIn(player.getInventory()));
    }

    @Override
    public int consumeForSubmit(ServerPlayer player, int amount) {
        return removeFrom(player.getInventory(), amount);
    }

    /** Counts matching items in the player's inventory. */
    public int countIn(Inventory inventory) {
        int total = 0;
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (item.matches(stack)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    /**
     * Removes up to {@code amount} matching items from the inventory.
     *
     * @return the number of items removed
     */
    public int removeFrom(Inventory inventory, int amount) {
        int removed = 0;
        for (int i = 0; i < inventory.getContainerSize() && removed < amount; i++) {
            ItemStack stack = inventory.getItem(i);
            if (item.matches(stack)) {
                int take = Math.min(stack.getCount(), amount - removed);
                stack.shrink(take);
                removed += take;
            }
        }
        if (removed > 0) {
            inventory.setChanged();
        }
        return removed;
    }
}
