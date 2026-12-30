package com.daqem.questlines.book.objective;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

class DisplayNamesTest {

    private static TranslatableContents contents(Component name) {
        return assertInstanceOf(TranslatableContents.class, name.getContents());
    }

    @Test
    void advancementsUseTheirTitleKey() {
        TranslatableContents name = contents(DisplayNames.advancement(Identifier.parse("minecraft:story/mine_stone")));
        assertEquals("advancements.story.mine_stone.title", name.getKey());
        assertEquals("Mine Stone", name.getFallback());
    }

    @Test
    void dimensionsUseTheirNamespacedKey() {
        TranslatableContents nether = contents(DisplayNames.dimension(Identifier.parse("minecraft:the_nether")));
        assertEquals("dimension.minecraft.the_nether", nether.getKey());
        assertEquals("The Nether", nether.getFallback());
        assertEquals("dimension.mymod.sky.islands", contents(DisplayNames.dimension(Identifier.parse("mymod:sky/islands"))).getKey(),
                "slashes become dots");
    }
}
