package com.daqem.questlines.book.parse;

import com.google.gson.JsonParseException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FieldExceptionTest {

    @Test
    void nestedFieldsBuildAPath() {
        FieldException error = assertThrows(FieldException.class, () -> FieldException.at("objectives[1]",
                () -> FieldException.at("components", () -> {
                    throw new JsonParseException("bad");
                })));
        assertEquals("objectives[1].components", error.field());
        assertEquals("bad", error.getMessage());
    }

    @Test
    void guessesTheFieldFromCommonMessages() {
        assertEquals("count", FieldException.guess("Invalid 'have_item': Invalid 'count', expected {\"minimum\":1}"));
        assertEquals("item", FieldException.guess("Missing item, expected to find a string"));
        assertEquals("item", FieldException.guess("Missing 'item'"));
        assertEquals("rolls", FieldException.guess("'rolls' must be at least 1"));
        assertEquals("components", FieldException.guess("Unknown data component 'minecraft:nope' in 'components'"));
        assertEquals("item", FieldException.guess("Unknown item 'minecraft:nope'"));
        assertNull(FieldException.guess("Something odd"));
        assertNull(FieldException.guess(null));
    }

    @Test
    void guessedFieldsAreAddedBelowTheWrappedOne() {
        FieldException error = assertThrows(FieldException.class, () -> FieldException.at("rewards[0]", () -> {
            throw new JsonParseException("'rolls' must be at least 1");
        }));
        assertEquals("rewards[0].rolls", error.field());
        assertEquals("requires[2]", FieldException.join("requires", "[2]"));
    }

    @Test
    void aGuessThatRepeatsTheWrappedFieldIsNotAddedAgain() {
        FieldException claim = assertThrows(FieldException.class, () -> FieldException.at("claim", () -> {
            throw new JsonParseException("'claim' must be manual, auto or auto_silent, not 'x'");
        }));
        assertEquals("claim", claim.field());
        FieldException nested = assertThrows(FieldException.class, () -> FieldException.at("defaults.shape", () -> {
            throw new JsonParseException("'shape' must be circle, square, diamond or hexagon, not 'star'");
        }));
        assertEquals("defaults.shape", nested.field());
    }
}
