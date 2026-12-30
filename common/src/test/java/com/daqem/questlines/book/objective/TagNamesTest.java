package com.daqem.questlines.book.objective;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TagNamesTest {

    @Test
    void keysFollowTheLoaderConvention() {
        assertEquals("tag.item.minecraft.logs", TagNames.key(Registries.ITEM, Identifier.parse("minecraft:logs")));
        assertEquals("tag.entity_type.c.bosses", TagNames.key(Registries.ENTITY_TYPE, Identifier.parse("c:bosses")));
        assertEquals("tag.block.mod.ores.deep", TagNames.key(Registries.BLOCK, Identifier.parse("mod:ores/deep")), "slashes become dots");
        assertEquals("tag.worldgen.biome.minecraft.is_ocean",
                TagNames.key(Registries.BIOME, Identifier.parse("minecraft:is_ocean")), "nested registries too");
    }

    @Test
    void namesFallBackToTheTagId() {
        Component name = TagNames.name(Registries.ITEM, Identifier.parse("c:ingots/iron"));
        TranslatableContents contents = assertInstanceOf(TranslatableContents.class, name.getContents());
        assertEquals("tag.item.c.ingots.iron", contents.getKey());
        assertEquals("#c:ingots/iron", contents.getFallback());
        assertEquals("#c:ingots/iron", name.getString(), "untranslated tags show their id");
    }
}
