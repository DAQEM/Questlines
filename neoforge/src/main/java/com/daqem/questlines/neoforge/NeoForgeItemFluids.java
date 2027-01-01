package com.daqem.questlines.neoforge;

import com.daqem.questlines.book.objective.HandIn;
import com.daqem.questlines.book.objective.ItemFluids;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.item.PlayerInventoryWrapper;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.function.Predicate;

/**
 * Drains fluid from items in a player's inventory through NeoForge's item fluid capability
 * ({@link Capabilities.Fluid#ITEM}): buckets, which only give a whole bucket, and tanks from other mods, which can pour
 * any amount. Everything happens in one root transaction that is only committed when not simulating; emptied
 * containers go back to the slot or inventory.
 */
final class NeoForgeItemFluids implements ItemFluids.Drainer {

    @Override
    public int drain(ServerPlayer player, Predicate<HandIn.Fluid> accepts, int max, boolean simulate) {
        int drained = 0;
        int slots = PlayerInventoryWrapper.of(player).size();
        try (Transaction transaction = Transaction.openRoot()) {
            for (int slot = 0; slot < slots && drained < max; slot++) {
                // A stack of buckets gives one bucket per extraction, so keep pouring until the slot gives nothing.
                while (drained < max) {
                    int poured = pour(ItemAccess.forPlayerSlot(player, slot), accepts, max - drained, transaction);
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
        return drained;
    }

    private static int pour(ItemAccess access, Predicate<HandIn.Fluid> accepts, int max, Transaction transaction) {
        if (access.getResource().isEmpty()) {
            return 0;
        }
        ResourceHandler<FluidResource> handler = access.getCapability(Capabilities.Fluid.ITEM);
        if (handler == null) {
            return 0;
        }
        for (int index = 0; index < handler.size(); index++) {
            FluidResource fluid = handler.getResource(index);
            if (!fluid.isEmpty() && accepts.test(new HandIn.Fluid(fluid.getFluid(), fluid.getComponentsPatch()))) {
                int poured = handler.extract(index, fluid, max, transaction);
                if (poured > 0) {
                    return poured;
                }
            }
        }
        return 0;
    }
}
