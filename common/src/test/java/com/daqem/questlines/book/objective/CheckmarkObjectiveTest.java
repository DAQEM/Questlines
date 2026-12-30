package com.daqem.questlines.book.objective;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CheckmarkObjectiveTest {

    @Test
    void aCheckmarkAlwaysCountsToOne() {
        CheckmarkObjective objective = new CheckmarkObjective(new ObjectiveProperties("read", 5, true, true, Component.literal("Read"), null));
        assertEquals(1, objective.count());
        assertEquals("read", objective.id());
        assertTrue(objective.optional());
        assertTrue(objective.hiddenUntilPrevious());
        assertEquals("Read", objective.displayText().getString());
    }

    @Test
    void isTickedByHandWithoutADefaultIcon() {
        CheckmarkObjective objective = new CheckmarkObjective(new ObjectiveProperties("read", 1, false, null, null));
        assertEquals("questlines:checkmark", objective.type().toString());
        assertEquals(CheckmarkObjective.TYPE, objective.type());
        assertEquals(ObjectiveKind.CHECKMARK, objective.kind());
        assertTrue(objective.kind().isManual());
        assertNull(objective.displayIcon());
        assertEquals(List.of(), objective.displayIcons());

        ItemStackTemplate book = new ItemStackTemplate(Items.BOOK);
        assertSame(book, new CheckmarkObjective(new ObjectiveProperties("read", 1, false, null, book)).displayIcon());
    }
}
