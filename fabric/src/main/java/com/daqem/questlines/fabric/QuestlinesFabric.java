package com.daqem.questlines.fabric;

import com.daqem.questlines.Questlines;
import com.daqem.questlines.block.QuestlinesBlocks;
import com.daqem.questlines.book.objective.ItemFluids;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.fabricmc.api.ModInitializer;

public class QuestlinesFabric implements ModInitializer {

    @Override
    public void onInitialize() {
        Questlines.init();
        ItemFluids.setDrainer(new FabricItemFluids());
        // Hoppers and item pipes find the station through Fabric's fallback for WorldlyContainer block entities.
        FluidStorage.SIDED.registerForBlockEntity((station, side) -> station.fluidHandler(StationFluidStorage::new),
                QuestlinesBlocks.SUBMISSION_STATION_ENTITY.get());
    }
}
