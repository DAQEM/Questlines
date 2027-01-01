package com.daqem.questlines.neoforge;

import com.daqem.questlines.Questlines;
import com.daqem.questlines.block.QuestlinesBlocks;
import com.daqem.questlines.book.objective.ItemFluids;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.transfer.item.WorldlyContainerWrapper;

@Mod(Questlines.MOD_ID)
public class QuestlinesNeoForge {

    public QuestlinesNeoForge(IEventBus modBus) {
        Questlines.init();
        ItemFluids.setDrainer(new NeoForgeItemFluids());
        modBus.addListener(QuestlinesNeoForge::registerCapabilities);
    }

    /** Lets hoppers and pipes put items and fluids into the Submission Station. */
    private static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.Item.BLOCK, QuestlinesBlocks.SUBMISSION_STATION_ENTITY.get(), WorldlyContainerWrapper::new);
        event.registerBlockEntity(Capabilities.Fluid.BLOCK, QuestlinesBlocks.SUBMISSION_STATION_ENTITY.get(),
                (station, side) -> station.fluidHandler(StationFluidHandler::new));
    }
}
