package com.daqem.questlines.neoforge;

import com.daqem.questlines.block.PendingFluid;
import com.daqem.questlines.block.SubmissionStationBlockEntity;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

/**
 * NeoForge fluid handler of a Submission Station: one insert-only tank that is always empty. Fluid is handed in when
 * the root transaction commits; an aborted transaction hands in nothing.
 */
final class StationFluidHandler extends SnapshotJournal<PendingFluid> implements ResourceHandler<FluidResource> {

    private final SubmissionStationBlockEntity station;
    private PendingFluid pending = PendingFluid.NONE;

    StationFluidHandler(SubmissionStationBlockEntity station) {
        this.station = station;
    }

    @Override
    public int size() {
        return 1;
    }

    @Override
    public FluidResource getResource(int index) {
        return FluidResource.EMPTY;
    }

    @Override
    public long getAmountAsLong(int index) {
        return 0;
    }

    @Override
    public long getCapacityAsLong(int index, FluidResource resource) {
        if (resource.isEmpty()) {
            return Integer.MAX_VALUE;
        }
        return station.acceptFluid(resource.getFluid(), resource.getComponentsPatch(), Integer.MAX_VALUE, true);
    }

    @Override
    public boolean isValid(int index, FluidResource resource) {
        return !resource.isEmpty() && station.acceptFluid(resource.getFluid(), resource.getComponentsPatch(), 1, true) > 0;
    }

    @Override
    public int insert(int index, FluidResource resource, int amount, TransactionContext transaction) {
        if (index != 0 || resource.isEmpty() || amount <= 0) {
            return 0;
        }
        int room = pending.room(station, resource.getFluid(), resource.getComponentsPatch(), amount);
        if (room <= 0) {
            return 0;
        }
        updateSnapshots(transaction);
        pending = pending.plus(resource.getFluid(), resource.getComponentsPatch(), room);
        return room;
    }

    @Override
    public int extract(int index, FluidResource resource, int amount, TransactionContext transaction) {
        return 0;
    }

    @Override
    protected PendingFluid createSnapshot() {
        return pending;
    }

    @Override
    protected void revertToSnapshot(PendingFluid snapshot) {
        pending = snapshot;
    }

    @Override
    protected void onRootCommit(PendingFluid originalState) {
        PendingFluid committed = pending;
        pending = PendingFluid.NONE;
        committed.handIn(station);
    }
}
