package com.daqem.questlines.progress;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class QuestStatsTest {

    private static final Identifier QUEST = Identifier.parse("pack:line/quest");
    private static final UUID A = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID B = UUID.fromString("00000000-0000-0000-0000-00000000000b");
    private static final UUID C = UUID.fromString("00000000-0000-0000-0000-00000000000c");

    @Test
    void medianOfOddEvenAndEmpty() {
        assertEquals(-1, QuestStats.median(List.of()));
        assertEquals(5, QuestStats.median(List.of(9, 5, 1)));
        assertEquals(4.5, QuestStats.median(List.of(1, 8, 4, 5)));
    }

    @Test
    void unlockAndCompleteAggregate() {
        QuestStats stats = new QuestStats();
        assertTrue(stats.unlocked(A, QUEST, 100));
        assertFalse(stats.unlocked(A, QUEST, 500), "An unlock counts once per player");
        stats.unlocked(B, QUEST, 0);
        stats.unlocked(C, QUEST, 0);
        stats.completed(A, QUEST, 400, true);
        stats.completed(B, QUEST, 1000, true);
        QuestStats.Entry entry = stats.get(QUEST);
        assertEquals(3, entry.unlocked());
        assertEquals(2, entry.completed());
        assertEquals(2.0 / 3.0, entry.completionRate(), 1e-9);
        assertEquals(List.of(300, 1000), entry.durations());
        assertEquals(650, entry.median());
        assertFalse(stats.isPending(A, QUEST), "Completing removes the pending unlock");
        assertTrue(stats.isPending(C, QUEST));
        // Repeats count as completions but not as players or samples.
        stats.completed(A, QUEST, 2000, false);
        assertEquals(3, entry.completions());
        assertEquals(2, entry.completed());
        assertEquals(2, entry.durations().size());
    }

    @Test
    void completionWithoutRecordedUnlockStillCountsThePlayer() {
        QuestStats stats = new QuestStats();
        stats.completed(A, QUEST, 50, true);
        assertEquals(1, stats.get(QUEST).unlocked());
        assertEquals(1, stats.get(QUEST).completed());
        assertTrue(stats.get(QUEST).durations().isEmpty());
        assertEquals(1.0, stats.get(QUEST).completionRate());
    }

    @Test
    void samplesAndPendingAreCapped() {
        QuestStats stats = new QuestStats();
        for (int i = 0; i < QuestStats.MAX_SAMPLES + 10; i++) {
            UUID player = new UUID(1, i);
            stats.unlocked(player, QUEST, 0);
            stats.completed(player, QUEST, i, true);
        }
        assertEquals(QuestStats.MAX_SAMPLES, stats.get(QUEST).durations().size());
        assertEquals(10, stats.get(QUEST).durations().getFirst(), "The oldest samples are dropped first");
        for (int i = 0; i < QuestStats.MAX_PENDING + 5; i++) {
            stats.unlocked(A, Identifier.parse("pack:many/q" + i), 0);
        }
        assertEquals(QuestStats.MAX_PENDING, stats.pendingCount(A));
    }

    @Test
    void aliasesMoveStatsToTheRenamedQuest() {
        Identifier old = Identifier.parse("pack:line/old_name");
        QuestStats stats = new QuestStats();
        stats.unlocked(A, old, 10);
        stats.unlocked(B, old, 0);
        stats.completed(B, old, 40, true);
        stats.unlocked(C, QUEST, 0);
        assertTrue(stats.migrateAliases(Map.of(old, QUEST)));
        assertNull(stats.get(old));
        assertEquals(3, stats.get(QUEST).unlocked());
        assertEquals(List.of(40), stats.get(QUEST).durations());
        assertTrue(stats.isPending(A, QUEST));
        stats.completed(A, QUEST, 30, true);
        assertEquals(List.of(40, 20), stats.get(QUEST).durations());
        assertFalse(stats.migrateAliases(Map.of(old, QUEST)));
    }

    @Test
    void resetAfterCompletionDoesNotCountThePlayerTwice() {
        QuestStats stats = new QuestStats();
        stats.unlocked(A, QUEST, 100);
        stats.completed(A, QUEST, 400, true);
        assertTrue(stats.reset(A, QUEST, true));
        assertFalse(stats.reset(A, QUEST, true), "A second reset changes nothing");
        assertTrue(stats.isReset(A, QUEST));
        assertFalse(stats.unlocked(A, QUEST, 500), "Reaching the quest again after a reset is not a new unlock");
        assertFalse(stats.isPending(A, QUEST));
        // The progress was reset, so the engine reports the next completion as the first one.
        stats.completed(A, QUEST, 900, true);
        QuestStats.Entry entry = stats.get(QUEST);
        assertEquals(1, entry.unlocked());
        assertEquals(1, entry.completed());
        assertEquals(2, entry.completions(), "A re-completion after a reset counts like a repeat");
        assertEquals(List.of(300), entry.durations(), "Only the first run is a time sample");
        assertFalse(stats.isReset(A, QUEST), "The re-completion clears the marker");
        // Another reset and run behave the same way.
        stats.reset(A, QUEST, true);
        stats.unlocked(A, QUEST, 1000);
        stats.completed(A, QUEST, 1100, true);
        assertEquals(1, entry.unlocked());
        assertEquals(1, entry.completed());
        assertEquals(3, entry.completions());
        assertEquals(1.0, entry.completionRate());
    }

    @Test
    void resetBeforeCompletionKeepsThePendingUnlock() {
        QuestStats stats = new QuestStats();
        stats.unlocked(A, QUEST, 100);
        assertFalse(stats.reset(A, QUEST, false));
        assertFalse(stats.isReset(A, QUEST));
        assertTrue(stats.isPending(A, QUEST));
        assertFalse(stats.unlocked(A, QUEST, 300));
        stats.completed(A, QUEST, 400, true);
        QuestStats.Entry entry = stats.get(QUEST);
        assertEquals(1, entry.unlocked());
        assertEquals(1, entry.completed());
        assertEquals(List.of(300), entry.durations(), "The time runs from the first unlock");
    }

    @Test
    void resetMarkersSurviveTheCodecAndAliases() {
        Identifier old = Identifier.parse("pack:line/old_name");
        QuestStats stats = new QuestStats();
        stats.completed(A, old, 50, true);
        stats.reset(A, old, true);
        JsonElement json = QuestStats.CODEC.encodeStart(JsonOps.INSTANCE, stats).getOrThrow();
        QuestStats read = QuestStats.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        assertTrue(read.isReset(A, old));
        assertTrue(read.migrateAliases(Map.of(old, QUEST)));
        assertTrue(read.isReset(A, QUEST));
        read.completed(A, QUEST, 80, true);
        assertEquals(1, read.get(QUEST).completed());
        assertEquals(2, read.get(QUEST).completions());
    }

    @Test
    void resetMarkersAreCapped() {
        QuestStats stats = new QuestStats();
        for (int i = 0; i < QuestStats.MAX_PENDING + 3; i++) {
            stats.reset(A, Identifier.parse("pack:many/q" + i), true);
        }
        assertFalse(stats.isReset(A, Identifier.parse("pack:many/q0")), "The oldest markers are dropped first");
        assertTrue(stats.isReset(A, Identifier.parse("pack:many/q" + (QuestStats.MAX_PENDING + 2))));
    }

    @Test
    void codecRoundTrip() {
        QuestStats stats = new QuestStats();
        stats.unlocked(A, QUEST, 5);
        stats.unlocked(B, QUEST, 5);
        stats.completed(B, QUEST, 25, true);
        JsonElement json = QuestStats.CODEC.encodeStart(JsonOps.INSTANCE, stats).getOrThrow();
        QuestStats read = QuestStats.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        assertEquals(2, read.get(QUEST).unlocked());
        assertEquals(List.of(20), read.get(QUEST).durations());
        assertTrue(read.isPending(A, QUEST));
        assertEquals(json, QuestStats.CODEC.encodeStart(JsonOps.INSTANCE, read).getOrThrow());
    }
}
