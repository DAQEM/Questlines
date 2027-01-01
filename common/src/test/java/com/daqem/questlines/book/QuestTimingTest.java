package com.daqem.questlines.book;

import com.daqem.questlines.progress.PlayerQuestData;
import com.daqem.questlines.progress.QuestProgress;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.time.ZoneId;
import java.time.ZonedDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuestTimingTest {

    private static final ZoneId UTC = ZoneId.of("UTC");

    private static QuestTiming parse(String json) {
        return QuestTiming.parse(JsonParser.parseString(json).getAsJsonObject());
    }

    private static long at(String iso) {
        return ZonedDateTime.parse(iso).toInstant().toEpochMilli();
    }

    @Test
    void defaultsToNone() {
        assertSame(QuestTiming.NONE, parse("{}"));
        assertSame(QuestTiming.NONE, parse("{\"repeat\": \"none\"}"));
    }

    @Test
    void parsesDurations() {
        assertEquals(90_000, QuestTiming.parseDuration("90s", "t"));
        assertEquals(9_000_000, QuestTiming.parseDuration("2h 30m", "t"));
        assertEquals(129_600_000, QuestTiming.parseDuration("1d12h", "t"));
        assertThrows(JsonParseException.class, () -> QuestTiming.parseDuration("soon", "t"));
        assertThrows(JsonParseException.class, () -> QuestTiming.parseDuration("5m later", "t"));
        assertThrows(JsonParseException.class, () -> QuestTiming.parseDuration("0s", "t"));
    }

    @Test
    void cooldownCountsFromCompletion() {
        QuestTiming timing = parse("{\"repeat\": \"2h\", \"max_completions\": 3, \"time_limit\": \"10m\"}");
        assertEquals(QuestTiming.Repeat.COOLDOWN, timing.repeat());
        assertEquals(600_000, timing.timeLimitMillis());
        assertEquals(1_000 + 7_200_000, timing.nextReset(1_000, UTC));
        assertTrue(timing.canRepeat(2));
        assertFalse(timing.canRepeat(3));
        assertEquals(QuestTiming.Repeat.COOLDOWN, parse("{\"repeat\": {\"cooldown\": \"30m\"}}").repeat());
    }

    @Test
    void dailyAndWeeklyResetAtMidnight() {
        long tuesdayEvening = at("2026-12-29T21:15:00Z[UTC]");
        assertEquals(at("2026-12-30T00:00:00Z[UTC]"), parse("{\"repeat\": \"daily\"}").nextReset(tuesdayEvening, UTC));
        assertEquals(at("2027-01-04T00:00:00Z[UTC]"), parse("{\"repeat\": \"weekly\"}").nextReset(tuesdayEvening, UTC));
        assertTrue(parse("{\"repeat\": \"daily\"}").canRepeat(1000));
    }

    @Test
    void restartKeepsCompletionsAndRoundTrips() {
        PlayerQuestData data = new PlayerQuestData();
        Identifier id = Identifier.fromNamespaceAndPath("pack", "line/daily");
        QuestProgress progress = data.getOrCreate(id);
        progress.setCount("o", 3);
        progress.setCompletedAt(5);
        progress.setClaimed(true);
        progress.setCompletions(2);
        progress.setStartedAt(4);
        progress.restart();
        assertEquals(0, progress.count("o"));
        assertFalse(progress.isCompleted() || progress.isClaimed());
        assertEquals(2, progress.completions());
        assertTrue(progress.isStarted(), "A quest completed before counts as started");
        assertFalse(progress.isEmpty(), "The completion count is kept when cleaning up");
        progress.setFailedAt(9);

        var json = PlayerQuestData.CODEC.encodeStart(JsonOps.INSTANCE, data).getOrThrow();
        QuestProgress decoded = PlayerQuestData.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow().get(id);
        assertEquals(2, decoded.completions());
        assertTrue(decoded.isFailed());
        assertEquals(9, decoded.failedAt());
    }

    @Test
    void parsesAvailabilityWindowAndFailTriggers() {
        QuestTiming timing = parse("{\"available_from\": \"2026-12-24T18:00Z\", \"available_until\": \"2026-12-26T00:00:00+00:00\","
                + " \"fail_on\": [\"death\", \"LOGOUT\"]}");
        assertTrue(timing.windowed());
        assertFalse(timing.isNone());
        assertEquals(at("2026-12-24T18:00:00Z[UTC]"), timing.availableFrom());
        assertFalse(timing.isOpen(at("2026-12-24T17:59:59Z[UTC]")));
        assertTrue(timing.isOpen(at("2026-12-25T12:00:00Z[UTC]")));
        assertFalse(timing.isOpen(at("2026-12-26T00:00:00Z[UTC]")));
        assertTrue(timing.failsOn(QuestTiming.FailTrigger.DEATH) && timing.failsOn(QuestTiming.FailTrigger.LOGOUT));
        assertTrue(parse("{\"fail_on\": \"death\"}").failsOn(QuestTiming.FailTrigger.DEATH));
        assertTrue(parse("{}").isOpen(0));

        // A date alone for available_until includes the whole day.
        assertEquals(at("2026-12-27T00:00:00Z[UTC]"), QuestTiming.parseDate("2026-12-26", "t", true, UTC));
        assertEquals(at("2026-12-26T00:00:00Z[UTC]"), QuestTiming.parseDate("2026-12-26", "t", false, UTC));
        assertEquals(at("2026-12-26T09:30:00Z[UTC]"), QuestTiming.parseDate("2026-12-26T09:30", "t", false, UTC));
        // An explicit offset wins over the zone; "Z" and a lowercase 't' are accepted like the ISO parsers do.
        ZoneId brussels = ZoneId.of("Europe/Brussels");
        assertEquals(at("2026-12-26T08:30:00Z[UTC]"), QuestTiming.parseDate("2026-12-26T09:30+01:00", "t", false, UTC));
        assertEquals(at("2026-12-26T09:30:15Z[UTC]"), QuestTiming.parseDate(" 2026-12-26t09:30:15Z ", "t", false, brussels));
        assertEquals(at("2026-12-26T08:30:00Z[UTC]"), QuestTiming.parseDate("2026-12-26T09:30", "t", false, brussels));
        assertThrows(JsonParseException.class, () -> QuestTiming.parseDate("2026-12-26T", "t", false, UTC));

        assertThrows(JsonParseException.class, () -> parse("{\"available_from\": \"christmas\"}"));
        assertThrows(JsonParseException.class, () -> parse("{\"available_from\": \"2026-12-26\", \"available_until\": \"2026-12-24\"}"));
        assertThrows(JsonParseException.class, () -> parse("{\"fail_on\": \"sneeze\"}"));
    }

    @Test
    void scheduledRepeatResetsAtTheNextFiring() {
        QuestTiming timing = parse("{\"repeat\": {\"schedule\": \"0 18 * * FRI\"}, \"max_completions\": 2}");
        assertEquals(QuestTiming.Repeat.SCHEDULE, timing.repeat());
        assertTrue(timing.repeats() && timing.canRepeat(1) && !timing.canRepeat(2));
        // Completed on Tuesday 2026-12-29: the quest starts over on Friday at 18:00.
        assertEquals(at("2027-01-01T18:00:00Z[UTC]"), timing.nextReset(at("2026-12-29T10:00:00Z[UTC]"), UTC));
        assertThrows(JsonParseException.class, () -> parse("{\"repeat\": {\"schedule\": \"0 18 * *\"}}"));
    }

    @Test
    void scheduledWindowOpensForItsDuration() {
        QuestTiming timing = parse("{\"available\": {\"schedule\": \"0 18 * * FRI\", \"for\": \"4h\"}}");
        assertTrue(timing.windowed());
        assertFalse(timing.isOpen(at("2027-01-01T17:59:00Z[UTC]"), UTC));
        assertTrue(timing.isOpen(at("2027-01-01T18:00:00Z[UTC]"), UTC));
        assertTrue(timing.isOpen(at("2027-01-01T21:59:00Z[UTC]"), UTC));
        assertFalse(timing.isOpen(at("2027-01-01T22:00:00Z[UTC]"), UTC));
        assertEquals(at("2027-01-01T18:00:00Z[UTC]"), timing.nextOpening(at("2026-12-29T10:00:00Z[UTC]"), UTC));
        assertEquals(at("2027-01-01T22:00:00Z[UTC]"), timing.windowEnd(at("2027-01-01T19:00:00Z[UTC]"), UTC));
        assertEquals(0, timing.windowEnd(at("2027-01-01T23:00:00Z[UTC]"), UTC));
        assertThrows(JsonParseException.class, () -> parse("{\"available\": {\"schedule\": \"0 18 * * FRI\"}}"));
    }

    @Test
    void scheduledWindowCombinesWithDates() {
        QuestTiming timing = parse("{\"available_until\": \"2027-01-05T00:00Z\", \"available\": {\"schedule\": \"@daily\", \"for\": \"1h\"}}");
        assertTrue(timing.isOpen(at("2027-01-04T00:30:00Z[UTC]"), UTC));
        assertFalse(timing.isOpen(at("2027-01-05T00:30:00Z[UTC]"), UTC));
        assertEquals(0, timing.nextOpening(at("2027-01-04T02:00:00Z[UTC]"), UTC));
    }
}
