package com.daqem.questlines.book;

import org.jetbrains.annotations.Nullable;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.ChronoUnit;
import java.util.BitSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * A cron-style schedule with the five classic fields {@code minute hour day-of-month month day-of-week}, for example
 * {@code "0 18 * * FRI"} (Fridays at 18:00) or {@code "30 6 1,15 * *"} (06:30 on the 1st and 15th).
 *
 * <ul>
 *     <li>Each field takes {@code *}, a value, a range {@code a-b}, a step {@code *}{@code /n} or {@code a-b/n}, and
 *     comma separated lists of those. {@code ?} means the same as {@code *}.</li>
 *     <li>Months take {@code JAN}-{@code DEC} and days of the week {@code SUN}-{@code SAT}; Sunday is 0 or 7.</li>
 *     <li>As in classic cron, when both day fields are restricted a day matches if either of them does.</li>
 *     <li>Shortcuts: {@code @yearly}, {@code @monthly}, {@code @weekly} (Sunday midnight), {@code @daily},
 *     {@code @hourly}.</li>
 * </ul>
 * Times are local to the zone passed in, which for quests is the server's time zone.
 */
public final class CronSchedule {

    private static final Map<String, String> MACROS = Map.of(
            "@yearly", "0 0 1 1 *",
            "@annually", "0 0 1 1 *",
            "@monthly", "0 0 1 * *",
            "@weekly", "0 0 * * 0",
            "@daily", "0 0 * * *",
            "@midnight", "0 0 * * *",
            "@hourly", "0 * * * *");
    private static final List<String> MONTHS = List.of("JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC");
    private static final List<String> DAYS = List.of("SUN", "MON", "TUE", "WED", "THU", "FRI", "SAT");
    /** Searches stop after this many years; {@link #parse} rejects schedules that never fire within it. */
    private static final int SEARCH_YEARS = 8;

    private final String expression;
    private final BitSet minutes;
    private final BitSet hours;
    private final BitSet days;
    private final BitSet months;
    private final BitSet weekdays;
    private final boolean anyDay;
    private final boolean anyWeekday;

    private CronSchedule(String expression, BitSet minutes, BitSet hours, BitSet days, BitSet months, BitSet weekdays,
                         boolean anyDay, boolean anyWeekday) {
        this.expression = expression;
        this.minutes = minutes;
        this.hours = hours;
        this.days = days;
        this.months = months;
        this.weekdays = weekdays;
        this.anyDay = anyDay;
        this.anyWeekday = anyWeekday;
    }

    /**
     * Parses a schedule.
     *
     * @throws IllegalArgumentException with a message for packmakers when the expression is invalid or never fires
     */
    public static CronSchedule parse(String text) {
        String trimmed = text.trim();
        String expanded = MACROS.getOrDefault(trimmed.toLowerCase(Locale.ROOT), trimmed);
        String[] fields = expanded.split("\\s+");
        if (fields.length != 5) {
            throw new IllegalArgumentException("a schedule needs 5 fields (minute hour day month weekday), like \"0 18 * * FRI\", not '" + text + "'");
        }
        BitSet minutes = field(fields[0], "minute", 0, 59, List.of(), 0);
        BitSet hours = field(fields[1], "hour", 0, 23, List.of(), 0);
        BitSet days = field(fields[2], "day of month", 1, 31, List.of(), 0);
        BitSet months = field(fields[3], "month", 1, 12, MONTHS, 1);
        BitSet weekdays = field(fields[4], "day of week", 0, 7, DAYS, 0);
        if (weekdays.get(7)) {
            weekdays.clear(7);
            weekdays.set(0);
        }
        CronSchedule schedule = new CronSchedule(trimmed, minutes, hours, days, months, weekdays,
                isAny(fields[2]), isAny(fields[4]));
        ZonedDateTime origin = ZonedDateTime.of(2000, 1, 1, 0, 0, 0, 0, ZoneId.of("UTC"));
        if (schedule.next(origin) == null) {
            throw new IllegalArgumentException("the schedule '" + text + "' never fires");
        }
        return schedule;
    }

    private static boolean isAny(String field) {
        return field.equals("*") || field.equals("?");
    }

    private static BitSet field(String text, String name, int min, int max, List<String> names, int nameOffset) {
        BitSet set = new BitSet(max + 1);
        for (String part : text.split(",")) {
            if (part.isEmpty()) {
                throw new IllegalArgumentException("empty value in the " + name + " field '" + text + "'");
            }
            int step = 1;
            String range = part;
            int slash = part.indexOf('/');
            if (slash >= 0) {
                step = number(part.substring(slash + 1), name, 1, max, List.of(), 0);
                range = part.substring(0, slash);
            }
            int from;
            int to;
            if (range.equals("*") || range.equals("?")) {
                from = min;
                to = max == 7 ? 6 : max;
            } else {
                int dash = range.indexOf('-');
                if (dash > 0) {
                    from = number(range.substring(0, dash), name, min, max, names, nameOffset);
                    to = number(range.substring(dash + 1), name, min, max, names, nameOffset);
                } else {
                    from = number(range, name, min, max, names, nameOffset);
                    to = slash >= 0 ? (max == 7 ? 6 : max) : from;
                }
            }
            if (to < from) {
                throw new IllegalArgumentException("the range '" + range + "' in the " + name + " field runs backwards");
            }
            for (int value = from; value <= to; value += step) {
                set.set(value);
            }
        }
        return set;
    }

    private static int number(String text, String name, int min, int max, List<String> names, int nameOffset) {
        int index = names.indexOf(text.toUpperCase(Locale.ROOT));
        if (index >= 0) {
            return index + nameOffset;
        }
        try {
            int value = Integer.parseInt(text);
            if (value < min || value > max) {
                throw new IllegalArgumentException("the " + name + " field must be " + min + "-" + max + ", not " + value);
            }
            return value;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("'" + text + "' is not a valid " + name);
        }
    }

    /** The expression as written. */
    public String expression() {
        return expression;
    }

    /** Whether the schedule fires at the start of this minute. */
    public boolean matches(LocalDateTime time) {
        return minutes.get(time.getMinute()) && hours.get(time.getHour()) && months.get(time.getMonthValue())
                && dayMatches(time);
    }

    private boolean dayMatches(LocalDateTime time) {
        boolean day = days.get(time.getDayOfMonth());
        boolean weekday = weekdays.get(time.getDayOfWeek() == DayOfWeek.SUNDAY ? 0 : time.getDayOfWeek().getValue());
        if (anyDay && anyWeekday) {
            return true;
        }
        if (anyDay) {
            return weekday;
        }
        if (anyWeekday) {
            return day;
        }
        return day || weekday;
    }

    /** The first moment strictly after {@code after} the schedule fires, or {@code null} if it never does. */
    public @Nullable ZonedDateTime next(ZonedDateTime after) {
        ZoneId zone = after.getZone();
        LocalDateTime limit = after.toLocalDateTime().plusYears(SEARCH_YEARS);
        LocalDateTime time = after.toLocalDateTime().truncatedTo(ChronoUnit.MINUTES).plusMinutes(1);
        while (time.isBefore(limit)) {
            if (!months.get(time.getMonthValue())) {
                time = time.withDayOfMonth(1).toLocalDate().plusMonths(1).atStartOfDay();
            } else if (!dayMatches(time)) {
                time = time.toLocalDate().plusDays(1).atStartOfDay();
            } else if (!hours.get(time.getHour())) {
                time = time.truncatedTo(ChronoUnit.HOURS).plusHours(1);
            } else if (!minutes.get(time.getMinute())) {
                time = time.plusMinutes(1);
            } else {
                ZonedDateTime zoned = ZonedDateTime.ofLocal(time, zone, null);
                if (zoned.isAfter(after)) {
                    return zoned;
                }
                time = time.plusMinutes(1);
            }
        }
        return null;
    }

    /** The latest moment at or before {@code at} the schedule fired, or {@code null} if it did not in the search range. */
    public @Nullable ZonedDateTime previous(ZonedDateTime at) {
        ZoneId zone = at.getZone();
        LocalDateTime limit = at.toLocalDateTime().minusYears(SEARCH_YEARS);
        LocalDateTime time = at.toLocalDateTime().truncatedTo(ChronoUnit.MINUTES);
        while (time.isAfter(limit)) {
            if (!months.get(time.getMonthValue())) {
                time = time.withDayOfMonth(1).toLocalDate().atStartOfDay().minusMinutes(1);
            } else if (!dayMatches(time)) {
                time = time.toLocalDate().atStartOfDay().minusMinutes(1);
            } else if (!hours.get(time.getHour())) {
                time = time.truncatedTo(ChronoUnit.HOURS).minusMinutes(1);
            } else if (!minutes.get(time.getMinute())) {
                time = time.minusMinutes(1);
            } else {
                ZonedDateTime zoned = ZonedDateTime.ofLocal(time, zone, null);
                if (!zoned.isAfter(at)) {
                    return zoned;
                }
                time = time.minusMinutes(1);
            }
        }
        return null;
    }

    /** {@link #next} in epoch milliseconds, or {@link Long#MAX_VALUE} if the schedule never fires again. */
    public long nextAfter(long epochMillis, ZoneId zone) {
        ZonedDateTime next = next(Instant.ofEpochMilli(epochMillis).atZone(zone));
        return next == null ? Long.MAX_VALUE : next.toInstant().toEpochMilli();
    }

    /** {@link #previous} in epoch milliseconds, or {@link Long#MIN_VALUE} if the schedule did not fire before. */
    public long previousAtOrBefore(long epochMillis, ZoneId zone) {
        ZonedDateTime previous = previous(Instant.ofEpochMilli(epochMillis).atZone(zone));
        return previous == null ? Long.MIN_VALUE : previous.toInstant().toEpochMilli();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof CronSchedule schedule && schedule.expression.equals(expression);
    }

    @Override
    public int hashCode() {
        return expression.hashCode();
    }

    @Override
    public String toString() {
        return expression;
    }
}
