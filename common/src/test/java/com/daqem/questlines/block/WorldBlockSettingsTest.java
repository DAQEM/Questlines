package com.daqem.questlines.block;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorldBlockSettingsTest {

    @Test
    void normalizesIdsChoicesAndNumbers() {
        Map<String, String> out = WorldBlockSettings.normalize(WorldBlockSettings.DETECTOR, Map.of(
                "quest", "start/first",
                "target", "NEAREST",
                "radius", " 12 ",
                "objective", "pulse"));
        assertEquals("minecraft:start/first", out.get("quest"));
        assertEquals("nearest", out.get("target"));
        assertEquals("12", out.get("radius"));
        assertEquals("pulse", out.get("objective"));

        assertEquals("questlines_test:line/a", WorldBlockSettings.normalize(WorldBlockSettings.DISPLAY,
                Map.of("quest", "questlines_test:line/a")).get("quest"));
    }

    @Test
    void emptyValueClearsASetting() {
        assertEquals("", WorldBlockSettings.normalize(WorldBlockSettings.BARRIER, Map.of("quest", "")).get("quest"));
        assertEquals("", WorldBlockSettings.normalize(WorldBlockSettings.BARRIER, Map.of("stage", "")).get("stage"));
    }

    @Test
    void rejectsBadValues() {
        assertThrows(IllegalArgumentException.class,
                () -> WorldBlockSettings.normalize(WorldBlockSettings.BOARD, Map.of("colour", "red")));
        assertThrows(IllegalArgumentException.class,
                () -> WorldBlockSettings.normalize(WorldBlockSettings.BOARD, Map.of("mode", "weekly")));
        assertThrows(IllegalArgumentException.class,
                () -> WorldBlockSettings.normalize(WorldBlockSettings.DISPLAY, Map.of("width", "5")));
        assertThrows(IllegalArgumentException.class,
                () -> WorldBlockSettings.normalize(WorldBlockSettings.DISPLAY, Map.of("height", "0")));
        assertThrows(IllegalArgumentException.class,
                () -> WorldBlockSettings.normalize(WorldBlockSettings.DISPLAY, Map.of("width", "wide")));
        assertThrows(IllegalArgumentException.class,
                () -> WorldBlockSettings.normalize(WorldBlockSettings.DISPLAY, Map.of("quest", "Not An Id")));
        assertThrows(IllegalArgumentException.class,
                () -> WorldBlockSettings.normalize(WorldBlockSettings.BARRIER, Map.of("stage", "has space")));
        assertThrows(IllegalArgumentException.class,
                () -> WorldBlockSettings.normalize(WorldBlockSettings.DETECTOR, Map.of("objective", "a:b")));
    }

    @Test
    void valueFallsBackToDefault() {
        assertEquals("questline", WorldBlockSettings.value(WorldBlockSettings.BOARD, Map.of(), "mode"));
        assertEquals("8", WorldBlockSettings.value(WorldBlockSettings.DETECTOR, Map.of(), "radius"));
        assertEquals("1", WorldBlockSettings.value(WorldBlockSettings.DISPLAY, Map.of("width", ""), "width"));
        assertEquals("3", WorldBlockSettings.value(WorldBlockSettings.DISPLAY, Map.of("width", "3"), "width"));
        assertEquals("", WorldBlockSettings.value(WorldBlockSettings.DISPLAY, Map.of(), "quest"));
        assertEquals("", WorldBlockSettings.value(WorldBlockSettings.DISPLAY, Map.of(), "unknown"));
    }

    @Test
    void barrierKeyFollowsRequirement() {
        assertNull(WorldBlockSettings.barrierKey(Map.of()));
        assertEquals("quest:pack:a", WorldBlockSettings.barrierKey(Map.of("quest", "pack:a", "stage", "s")));
        assertEquals("stage:s", WorldBlockSettings.barrierKey(Map.of("requirement", "stage", "quest", "pack:a", "stage", "s")));
        assertNull(WorldBlockSettings.barrierKey(Map.of("requirement", "stage", "quest", "pack:a")));
    }

    @Test
    void barrierStatePassability() {
        int barrierOff = 1 << WorldBlockType.QUEST_BARRIER.ordinal();
        BarrierAccess.State state = new BarrierAccess.State(0, false, Set.of("quest:pack:a"));
        assertTrue(state.canPass("quest:pack:a"));
        assertFalse(state.canPass("quest:pack:b"));
        assertFalse(state.canPass(null), "an unconfigured barrier is solid");

        BarrierAccess.State disabled = new BarrierAccess.State(barrierOff, false, Set.of("quest:pack:a"));
        assertFalse(disabled.canPass("quest:pack:a"), "a disabled barrier fails closed");

        BarrierAccess.State bypass = new BarrierAccess.State(barrierOff, true, Set.of());
        assertTrue(bypass.canPass(null));
        assertTrue(bypass.canPass("stage:anything"));

        // Other disabled blocks do not affect barriers.
        int boardOff = 1 << WorldBlockType.QUEST_BOARD.ordinal();
        assertTrue(new BarrierAccess.State(boardOff, false, Set.of("stage:s")).canPass("stage:s"));
    }

    @Test
    void everyTypeHasUniqueSettingKeysAndDefaults() {
        for (WorldBlockType type : WorldBlockType.values()) {
            long distinct = type.settings().stream().map(WorldBlockSettings.Setting::key).distinct().count();
            assertEquals(type.settings().size(), distinct, type.name());
            for (WorldBlockSettings.Setting setting : type.settings()) {
                if (!setting.defaultValue().isEmpty()) {
                    assertEquals(setting.defaultValue(), setting.normalize(setting.defaultValue()), setting.key());
                }
            }
        }
    }

    /** Block entities save these strings, so the constants must keep reading worlds saved before. */
    @Test
    void choiceValuesAreTheSavedStrings() {
        assertEquals(List.of("questline", "daily"), WorldBlockSettings.find(WorldBlockSettings.BOARD, WorldBlockSettings.MODE).choices());
        assertEquals(List.of("player", "team"), WorldBlockSettings.find(WorldBlockSettings.STATION, WorldBlockSettings.BINDING).choices());
        assertEquals(List.of("quest", "stage"), WorldBlockSettings.find(WorldBlockSettings.BARRIER, WorldBlockSettings.REQUIREMENT).choices());
        assertEquals(List.of("owner", "nearest"), WorldBlockSettings.find(WorldBlockSettings.DETECTOR, WorldBlockSettings.TARGET).choices());
        assertEquals(List.of("signal", "trigger"), WorldBlockSettings.find(WorldBlockSettings.DETECTOR, WorldBlockSettings.MODE).choices());
    }
}
