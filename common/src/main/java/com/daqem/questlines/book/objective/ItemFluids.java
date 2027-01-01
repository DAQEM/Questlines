package com.daqem.questlines.book.objective;

import com.daqem.questlines.engine.RewardInbox;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.function.Predicate;

/**
 * Takes fluid out of fluid containers in a player's inventory, for handing in {@code submit_fluid} from the quest book.
 * The Fabric and NeoForge modules install a drainer on the loader's item fluid API, which empties buckets and also
 * pours part of what tanks and cells from other mods hold. Without one, only vanilla buckets are emptied.
 * <p>
 * A drainer never takes more than asked: a bucket is only emptied when at least 1000 mB are asked for, so a quest that
 * misses 250 mB never swallows a whole bucket.
 */
public final class ItemFluids {

    /** Drains fluid from the containers in a player's inventory. */
    @FunctionalInterface
    public interface Drainer {
        /**
         * Drains up to {@code max} millibuckets of fluid that {@code accepts} takes from the containers in the player's
         * inventory, giving back emptied containers.
         *
         * @param simulate only count what would be drained
         * @return the millibuckets drained (or that would be)
         */
        int drain(ServerPlayer player, Predicate<HandIn.Fluid> accepts, int max, boolean simulate);
    }

    private static Drainer drainer = ItemFluids::drainBuckets;

    private ItemFluids() {
    }

    /** Installs the loader's drainer; called by the Fabric and NeoForge modules on start. */
    public static void setDrainer(Drainer loaderDrainer) {
        drainer = loaderDrainer;
    }

    /** See {@link Drainer#drain}. */
    public static int drain(ServerPlayer player, Predicate<HandIn.Fluid> accepts, int max, boolean simulate) {
        return max <= 0 ? 0 : drainer.drain(player, accepts, max, simulate);
    }

    /** Whole vanilla buckets only, the fallback without a loader drainer. */
    static int drainBuckets(ServerPlayer player, Predicate<HandIn.Fluid> accepts, int max, boolean simulate) {
        int wanted = max / ObjectiveUnit.BUCKET;
        Inventory inventory = player.getInventory();
        int removed = 0;
        for (int i = 0; i < inventory.getContainerSize() && removed < wanted; i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.getItem() instanceof BucketItem bucket && accepts.test(new HandIn.Fluid(bucket.getContent()))) {
                int take = Math.min(stack.getCount(), wanted - removed);
                if (!simulate) {
                    stack.shrink(take);
                }
                removed += take;
            }
        }
        if (removed > 0 && !simulate) {
            inventory.setChanged();
            RewardInbox.give(player, new ItemStack(Items.BUCKET, removed));
        }
        return removed * ObjectiveUnit.BUCKET;
    }
}
