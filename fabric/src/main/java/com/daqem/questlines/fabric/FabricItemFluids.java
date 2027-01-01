package com.daqem.questlines.fabric;

import com.daqem.questlines.book.objective.HandIn;
import com.daqem.questlines.book.objective.ItemFluids;
import net.fabricmc.fabric.api.transfer.v1.context.ContainerItemContext;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.item.PlayerInventoryStorage;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.storage.base.SingleSlotStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.server.level.ServerPlayer;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Drains fluid from items in a player's inventory through Fabric's item fluid storage ({@link FluidStorage#ITEM}):
 * buckets, which only give a whole bucket, and tanks from other mods, which can pour any amount. Everything happens in
 * one transaction that is only committed when not simulating; emptied containers go back to the slot or inventory.
 */
final class FabricItemFluids implements ItemFluids.Drainer {

    private static final long UNITS_PER_MB = FluidConstants.BUCKET / 1000;

    @Override
    public int drain(ServerPlayer player, Predicate<HandIn.Fluid> accepts, int max, boolean simulate) {
        long wanted = (long) max * UNITS_PER_MB;
        long drained = 0;
        try (Transaction transaction = Transaction.openOuter()) {
            for (SingleSlotStorage<ItemVariant> slot : PlayerInventoryStorage.of(player).getSlots()) {
                // A stack of buckets gives one bucket per extraction, so keep pouring until the slot gives nothing.
                while (wanted - drained >= UNITS_PER_MB && !slot.isResourceBlank()) {
                    long poured = pour(player, slot, accepts, (wanted - drained) / UNITS_PER_MB * UNITS_PER_MB, transaction);
                    if (poured <= 0) {
                        break;
                    }
                    drained += poured;
                }
            }
            if (!simulate) {
                transaction.commit();
            }
        }
        return (int) (drained / UNITS_PER_MB);
    }

    private static long pour(ServerPlayer player, SingleSlotStorage<ItemVariant> slot, Predicate<HandIn.Fluid> accepts,
                             long max, Transaction transaction) {
        Storage<FluidVariant> storage = ContainerItemContext.ofPlayerSlot(player, slot).find(FluidStorage.ITEM);
        if (storage == null) {
            return 0;
        }
        Set<FluidVariant> fluids = new LinkedHashSet<>();
        for (StorageView<FluidVariant> view : storage.nonEmptyViews()) {
            fluids.add(view.getResource());
        }
        for (FluidVariant fluid : fluids) {
            if (accepts.test(new HandIn.Fluid(fluid.getFluid(), fluid.getComponentsPatch()))) {
                long poured = storage.extract(fluid, max, transaction);
                if (poured > 0) {
                    return poured;
                }
            }
        }
        return 0;
    }
}
