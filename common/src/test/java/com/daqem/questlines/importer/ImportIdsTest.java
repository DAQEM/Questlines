package com.daqem.questlines.importer;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ImportIdsTest {

    @Test
    void slugsAreReadableAndSafe() {
        assertEquals("punch_a_tree", ImportIds.slug("Punch a Tree!", "x"));
        assertEquals("steves_house", ImportIds.slug("Steve's House", "x"));
        assertEquals("creme_brulee", ImportIds.slug("Crème Brûlée", "x"));
        assertEquals("a_b", ImportIds.slug("  __A -- b__ ", "x"));
        assertEquals("fallback", ImportIds.slug("§%$!", "fallback"));
        assertEquals("fallback", ImportIds.slug(null, "fallback"));
        String longSlug = ImportIds.slug("the quick brown fox jumps over the lazy dog again and again", "x");
        assertTrue(longSlug.length() <= ImportIds.MAX_LENGTH, longSlug);
        assertFalse(longSlug.endsWith("_"));
        assertTrue(longSlug.matches("[a-z0-9_]+"));
    }

    @Test
    void allocatesUniqueNamesPerScope() {
        ImportIds ids = new ImportIds();
        assertEquals("quest", ids.allocate("line_a", "quest"));
        assertEquals("quest_2", ids.allocate("line_a", "quest"));
        assertEquals("quest", ids.allocate("line_b", "quest"));
        assertTrue(ids.reserve("line_a", "kept"));
        assertFalse(ids.reserve("line_a", "kept"));
        assertEquals("kept_2", ids.allocate("line_a", "kept"));
        assertTrue(ids.taken("line_a", "quest_2"));
    }
}
