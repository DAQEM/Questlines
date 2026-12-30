package com.daqem.questlines.book.objective;

import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FluidMatcherTest {

    @Test
    void matchesFluidById() {
        FluidMatcher matcher = FluidMatcher.parse("minecraft:water");
        assertSame(Fluids.WATER, matcher.fluid());
        assertNull(matcher.tag());
        assertTrue(matcher.matches(Fluids.WATER));
        assertFalse(matcher.matches(Fluids.LAVA));
        assertFalse(matcher.matches(Fluids.EMPTY));
        assertEquals("minecraft:water", matcher.serialize());
        assertEquals("block.minecraft.water", ((TranslatableContents) matcher.name().getContents()).getKey());
    }

    @Test
    void parsesTag() {
        FluidMatcher matcher = FluidMatcher.parse("#minecraft:lava");
        assertNull(matcher.fluid());
        assertEquals(FluidTags.LAVA, matcher.tag());
        assertEquals("#minecraft:lava", matcher.serialize());
        assertFalse(matcher.matches(Fluids.EMPTY));
    }

    @Test
    void rejectsUnknownAndEmptyFluids() {
        assertThrows(IllegalArgumentException.class, () -> FluidMatcher.parse("minecraft:not_a_fluid"));
        assertThrows(IllegalArgumentException.class, () -> FluidMatcher.parse("minecraft:empty"));
    }

    @Test
    void acceptsOnlyPlainMatchingFluid() {
        SubmitFluidObjective objective = new SubmitFluidObjective(
                new ObjectiveProperties("tank", 2000, false, false, null, null), FluidMatcher.parse("minecraft:water"));
        assertTrue(objective.acceptsHandIn(new HandIn.Fluid(Fluids.WATER, DataComponentPatch.EMPTY)));
        assertFalse(objective.acceptsHandIn(new HandIn.Fluid(Fluids.LAVA, DataComponentPatch.EMPTY)));
        assertEquals(ObjectiveKind.HAND_IN, objective.kind());
    }
}
