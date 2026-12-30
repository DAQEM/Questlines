package com.daqem.questlines.book;

import com.daqem.questlines.book.objective.CountMode;
import com.google.gson.JsonParseException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BookEnumsTest {

    @Test
    void valuesIgnoreCaseAndSurroundingSpaces() {
        assertEquals(ClaimMode.AUTO_SILENT, ClaimMode.parse(" Auto_Silent "));
        assertEquals(ProgressScope.TEAM, ProgressScope.parse(" team"));
        assertEquals(Visibility.REQUIREMENTS_VISIBLE, Visibility.parse("REQUIREMENTS_VISIBLE"));
        assertEquals(Requirement.State.STARTED, Requirement.State.parse("state", "started "));
        assertEquals(CountMode.ITEM_COUNT, CountMode.parse("item_count"));
    }

    @Test
    void everyEnumNamesItsFieldAndTheAllowedValues() {
        assertEquals("'claim' must be manual, auto or auto_silent, not 'foo'", message(() -> ClaimMode.parse("foo")));
        assertEquals("'accept' must be auto or manual, not 'x'", message(() -> AcceptMode.parse("x")));
        assertEquals("'visibility' must be always, requirements_visible, unlocked, completed or never, not 'hidden'",
                message(() -> Visibility.parse("hidden")));
        assertEquals("'shape' must be circle, square, diamond or hexagon, not 'star'", message(() -> QuestShape.parse("star")));
        assertEquals("'objectives_order' must be any or sequential, not 'random'", message(() -> ObjectiveOrder.parse("random")));
        assertEquals("'count_mode' must be occurrences, item_count or distance, not 'all'", message(() -> CountMode.parse("all")));
        assertEquals("'requirement_state' must be completed or started, not 'done'",
                message(() -> Requirement.State.parse("requirement_state", "done")));
        assertEquals("'scope' must be player, team or server, not 'guild'", message(() -> ProgressScope.parse("guild")));
    }

    @Test
    void backgroundModesKeepTheirOtherNames() {
        assertEquals(Appearance.CanvasBackground.Mode.TILE, Appearance.CanvasBackground.Mode.parse("repeat"));
        assertEquals(Appearance.CanvasBackground.Mode.STRETCH, Appearance.CanvasBackground.Mode.parse(" Fill"));
        assertEquals(Appearance.CanvasBackground.Mode.STRETCH, Appearance.CanvasBackground.Mode.parse("stretch"));
        assertEquals("'mode' must be tile or stretch, not 'zoom'", message(() -> Appearance.CanvasBackground.Mode.parse("zoom")));
    }

    @Test
    void namesAreLowerCase() {
        assertEquals(List.of("player", "team", "server"), BookEnums.names(ProgressScope.values()));
        assertEquals("auto_silent", BookEnums.name(ClaimMode.AUTO_SILENT));
    }

    private static String message(Runnable parse) {
        return assertThrows(JsonParseException.class, parse::run).getMessage();
    }
}
