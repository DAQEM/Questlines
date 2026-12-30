package com.daqem.questlines.book.objective;

import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.world.item.ItemStack;

/**
 * Something a block hands in for a player, such as items or fluid put into a Submission Station by a hopper or pipe.
 * Hand-in objectives say which resources they take with {@link Objective#acceptsHandIn(HandIn)}.
 */
public sealed interface HandIn {

    /** Items; the stack's count is ignored, the amount is passed separately. */
    record Items(ItemStack stack) implements HandIn {
    }

    /** Fluid, measured in millibuckets. */
    record Fluid(net.minecraft.world.level.material.Fluid fluid, DataComponentPatch components) implements HandIn {

        public Fluid(net.minecraft.world.level.material.Fluid fluid) {
            this(fluid, DataComponentPatch.EMPTY);
        }
    }
}
