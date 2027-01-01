package com.daqem.questlines.book.objective;

import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Needs the vanilla built-in registries, so the game is bootstrapped once. */
class ItemMatcherTest {

    @Test
    void matchesItemById() {
        ItemMatcher matcher = ItemMatcher.parse("minecraft:cobblestone");
        assertSame(Items.COBBLESTONE, matcher.item());
        assertNull(matcher.tag());
        // Non-empty stacks need data components bound from a loaded registry, which a plain bootstrap does not do;
        // matching real stacks is covered by the in-game tests.
        assertFalse(matcher.matches(ItemStack.EMPTY));
        assertEquals("minecraft:cobblestone", matcher.serialize());
    }

    @Test
    void parsesTag() {
        ItemMatcher matcher = ItemMatcher.parse("#minecraft:logs");
        assertNull(matcher.item());
        assertEquals(ItemTags.LOGS, matcher.tag());
        assertEquals("#minecraft:logs", matcher.serialize());
        assertEquals("#minecraft:logs", matcher.name().getString());
    }

    @Test
    void rejectsUnknownAndAirItems() {
        assertThrows(IllegalArgumentException.class, () -> ItemMatcher.parse("minecraft:not_an_item"));
        assertThrows(IllegalArgumentException.class, () -> ItemMatcher.parse("minecraft:air"));
    }
}
