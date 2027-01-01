package com.daqem.questlines.book;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CronScheduleTest {

    private static final ZoneId UTC = ZoneId.of("UTC");

    private static ZonedDateTime at(String local) {
        return LocalDateTime.parse(local).atZone(UTC);
    }

    @Test
    void firesOnFridayEvenings() {
        CronSchedule schedule = CronSchedule.parse("0 18 * * FRI");
        // 2026-12-29 is a Tuesday.
        assertEquals(at("2027-01-01T18:00"), schedule.next(at("2026-12-29T12:00")));
        assertEquals(at("2027-01-08T18:00"), schedule.next(at("2027-01-01T18:00")));
        assertEquals(at("2026-12-25T18:00"), schedule.previous(at("2026-12-29T12:00")));
        assertEquals(at("2027-01-01T18:00"), schedule.previous(at("2027-01-01T18:00")));
        assertTrue(schedule.matches(LocalDateTime.parse("2027-01-01T18:00")));
        assertFalse(schedule.matches(LocalDateTime.parse("2027-01-01T18:01")));
    }

    @Test
    void supportsListsRangesStepsAndNames() {
        CronSchedule quarterHours = CronSchedule.parse("*/15 9-17 * * MON-FRI");
        assertEquals(at("2026-12-29T09:15"), quarterHours.next(at("2026-12-29T09:00")));
        assertEquals(at("2027-01-01T09:00"), quarterHours.next(at("2026-12-31T17:45")));
        assertEquals(at("2027-01-04T09:00"), quarterHours.next(at("2027-01-01T17:50")));

        CronSchedule twiceMonthly = CronSchedule.parse("30 6 1,15 * *");
        assertEquals(at("2027-01-01T06:30"), twiceMonthly.next(at("2026-12-29T00:00")));
        assertEquals(at("2027-01-15T06:30"), twiceMonthly.next(at("2027-01-01T06:30")));

        CronSchedule summer = CronSchedule.parse("0 0 1 jun-aug *");
        assertEquals(at("2027-06-01T00:00"), summer.next(at("2026-12-29T00:00")));
        assertEquals(at("2026-08-01T00:00"), summer.previous(at("2026-12-29T00:00")));

        CronSchedule offsetStep = CronSchedule.parse("5/20 * * * *");
        assertEquals(at("2026-12-29T10:25"), offsetStep.next(at("2026-12-29T10:05")));
    }

    @Test
    void sundayIsZeroOrSeven() {
        assertEquals(CronSchedule.parse("0 12 * * 0").next(at("2026-12-29T00:00")),
                CronSchedule.parse("0 12 * * 7").next(at("2026-12-29T00:00")));
        assertEquals(at("2027-01-03T12:00"), CronSchedule.parse("0 12 * * SUN").next(at("2026-12-29T00:00")));
    }

    @Test
    void restrictedDayFieldsMatchEither() {
        // Classic cron: the 13th of the month or any Friday.
        CronSchedule schedule = CronSchedule.parse("0 0 13 * FRI");
        assertEquals(at("2027-01-01T00:00"), schedule.next(at("2026-12-29T00:00")));
        assertEquals(at("2027-01-08T00:00"), schedule.next(at("2027-01-01T00:00")));
        assertEquals(at("2027-01-13T00:00"), schedule.next(at("2027-01-08T00:00")));
    }

    @Test
    void macros() {
        assertEquals(at("2027-01-01T00:00"), CronSchedule.parse("@yearly").next(at("2026-12-29T00:00")));
        assertEquals(at("2026-12-30T00:00"), CronSchedule.parse("@daily").next(at("2026-12-29T00:00")));
        assertEquals(at("2026-12-29T01:00"), CronSchedule.parse("@hourly").next(at("2026-12-29T00:00")));
        assertEquals(at("2027-01-03T00:00"), CronSchedule.parse("@weekly").next(at("2026-12-29T00:00")));
    }

    @Test
    void leapDays() {
        CronSchedule schedule = CronSchedule.parse("0 0 29 2 *");
        assertEquals(at("2028-02-29T00:00"), schedule.next(at("2026-12-29T00:00")));
    }

    @Test
    void rejectsInvalidSchedules() {
        assertThrows(IllegalArgumentException.class, () -> CronSchedule.parse("0 18 * *"));
        assertThrows(IllegalArgumentException.class, () -> CronSchedule.parse("60 * * * *"));
        assertThrows(IllegalArgumentException.class, () -> CronSchedule.parse("0 24 * * *"));
        assertThrows(IllegalArgumentException.class, () -> CronSchedule.parse("0 0 * * FUNDAY"));
        assertThrows(IllegalArgumentException.class, () -> CronSchedule.parse("0 0 10-5 * *"));
        assertThrows(IllegalArgumentException.class, () -> CronSchedule.parse("*/0 * * * *"));
        assertThrows(IllegalArgumentException.class, () -> CronSchedule.parse("0 0 31 2 *"));
    }

    @Test
    void followsDaylightSavingTime() {
        ZoneId amsterdam = ZoneId.of("Europe/Amsterdam");
        CronSchedule daily = CronSchedule.parse("0 18 * * *");
        ZonedDateTime beforeSwitch = LocalDateTime.parse("2027-03-27T19:00").atZone(amsterdam);
        ZonedDateTime next = daily.next(beforeSwitch);
        assertEquals(LocalDateTime.parse("2027-03-28T18:00"), next.toLocalDateTime());
        // The clocks go forward that night, so only 22 real hours pass.
        assertEquals(22 * 3_600_000L, next.toInstant().toEpochMilli() - beforeSwitch.toInstant().toEpochMilli());
    }
}
