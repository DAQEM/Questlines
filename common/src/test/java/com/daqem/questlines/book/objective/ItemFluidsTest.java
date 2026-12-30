package com.daqem.questlines.book.objective;

import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

class ItemFluidsTest {

    @AfterEach
    void restoreTheBucketDrainer() {
        ItemFluids.setDrainer(ItemFluids::drainBuckets);
    }

    @Test
    void drainUsesTheInstalledDrainer() {
        List<String> calls = new ArrayList<>();
        ItemFluids.setDrainer((player, accepts, max, simulate) -> {
            calls.add(max + (simulate ? " simulated" : " drained") + (accepts.test(new HandIn.Fluid(Fluids.WATER)) ? " water" : ""));
            return Math.min(max, 750);
        });
        Predicate<HandIn.Fluid> water = fluid -> fluid.fluid() == Fluids.WATER;
        assertEquals(500, ItemFluids.drain(null, water, 500, true));
        assertEquals(750, ItemFluids.drain(null, fluid -> false, 2000, false));
        assertEquals(List.of("500 simulated water", "2000 drained"), calls);
    }

    @Test
    void nothingAskedDrainsNothing() {
        ItemFluids.setDrainer((player, accepts, max, simulate) -> {
            throw new AssertionError("the drainer is not asked for 0 mB");
        });
        assertEquals(0, ItemFluids.drain(null, fluid -> true, 0, false));
        assertEquals(0, ItemFluids.drain(null, fluid -> true, -5, true));
    }
}
