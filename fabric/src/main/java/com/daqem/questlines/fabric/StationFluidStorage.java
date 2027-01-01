package com.daqem.questlines.fabric;

import com.daqem.questlines.block.PendingFluid;
import com.daqem.questlines.block.SubmissionStationBlockEntity;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidConstants;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.base.InsertionOnlyStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.fabricmc.fabric.api.transfer.v1.transaction.base.SnapshotParticipant;

/**
 * Fabric fluid storage of a Submission Station. Pipes insert inside a transaction; the fluid is handed in when the
 * outermost transaction commits, and an aborted transaction hands in nothing. Amounts are whole millibuckets.
 */
final class StationFluidStorage extends SnapshotParticipant<PendingFluid> implements InsertionOnlyStorage<FluidVariant> {

    private static final long UNITS_PER_MB = FluidConstants.BUCKET / 1000;

    private final SubmissionStationBlockEntity station;
    private PendingFluid pending = PendingFluid.NONE;

    StationFluidStorage(SubmissionStationBlockEntity station) {
        this.station = station;
    }

    @Override
    public long insert(FluidVariant resource, long maxAmount, TransactionContext transaction) {
        if (resource.isBlank() || maxAmount < UNITS_PER_MB) {
            return 0;
        }
        int room = pending.room(station, resource.getFluid(), resource.getComponentsPatch(), maxAmount / UNITS_PER_MB);
        if (room <= 0) {
            return 0;
        }
        updateSnapshots(transaction);
        pending = pending.plus(resource.getFluid(), resource.getComponentsPatch(), room);
        return room * UNITS_PER_MB;
    }

    @Override
    protected PendingFluid createSnapshot() {
        return pending;
    }

    @Override
    protected void readSnapshot(PendingFluid snapshot) {
        pending = snapshot;
    }

    @Override
    protected void onFinalCommit() {
        PendingFluid committed = pending;
        pending = PendingFluid.NONE;
        committed.handIn(station);
    }
}
