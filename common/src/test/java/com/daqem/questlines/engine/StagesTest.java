package com.daqem.questlines.engine;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Stage name validation in {@link Stages}. Holding and granting stages reads players and world data, which needs a
 * running server; the setters still validate the name before they touch either.
 */
class StagesTest {

    @Test
    void acceptsLowercaseNamesWithSeparators() {
        assertTrue(Stages.isValid("iron_age"));
        assertTrue(Stages.isValid("pack:chapter/2.5-end"));
        assertTrue(Stages.isValid("a".repeat(64)));
    }

    @Test
    void rejectsEmptyLongUppercaseAndSpacedNames() {
        assertFalse(Stages.isValid(null));
        assertFalse(Stages.isValid(""));
        assertFalse(Stages.isValid("a".repeat(65)));
        assertFalse(Stages.isValid("Iron_Age"));
        assertFalse(Stages.isValid("iron age"));
        assertFalse(Stages.isValid("iron!"));
    }

    @Test
    void settersRefuseInvalidNamesBeforeAnythingElse() {
        IllegalArgumentException player = assertThrows(IllegalArgumentException.class, () -> Stages.set(null, "Bad Name", true));
        assertEquals("Invalid stage name: Bad Name", player.getMessage());
        assertThrows(IllegalArgumentException.class, () -> Stages.setTeam(null, "", true));
        assertThrows(IllegalArgumentException.class, () -> Stages.setServer(null, "UPPER", false));
    }
}
