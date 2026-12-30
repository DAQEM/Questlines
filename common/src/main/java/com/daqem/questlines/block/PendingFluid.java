package com.daqem.questlines.block;

import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/**
 * Fluid a pipe has put into a Submission Station inside a transaction that has not committed yet, in millibuckets.
 * Immutable, so the loaders' transaction systems can keep it as a snapshot. The Fabric and NeoForge fluid handlers
 * only translate their own fluid types and units to this.
 */
public record PendingFluid(Fluid fluid, DataComponentPatch components, int amount) {

    public static final PendingFluid NONE = new PendingFluid(Fluids.EMPTY, DataComponentPatch.EMPTY, 0);

    /**
     * How much more of a fluid the station takes on top of what is pending, at most {@code requested}. Nothing for a
     * fluid other than the pending one, since one transaction hands in one fluid.
     */
    public int room(SubmissionStationBlockEntity station, Fluid fluid, DataComponentPatch components, long requested) {
        if (amount > 0 && !(this.fluid == fluid && this.components.equals(components))) {
            return 0;
        }
        int capped = (int) Math.min((long) Integer.MAX_VALUE - amount, requested);
        return station.acceptFluid(fluid, components, amount + capped, true) - amount;
    }

    /** This pending fluid with {@code more} millibuckets of {@code fluid} added. */
    public PendingFluid plus(Fluid fluid, DataComponentPatch components, int more) {
        return new PendingFluid(fluid, components, amount + more);
    }

    /** Hands the pending fluid in to the station, once the transaction commits. */
    public void handIn(SubmissionStationBlockEntity station) {
        if (amount > 0) {
            station.acceptFluid(fluid, components, amount, false);
        }
    }
}
