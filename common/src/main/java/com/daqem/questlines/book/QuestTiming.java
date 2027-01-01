package com.daqem.questlines.book;

import com.daqem.arc.api.action.IAction;
import com.daqem.questlines.book.parse.EventObjectiveParser;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import net.minecraft.resources.Identifier;
import net.minecraft.util.GsonHelper;
import org.jetbrains.annotations.Nullable;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.time.temporal.TemporalAccessor;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * When a quest repeats and how long it may take.
 *
 * <ul>
 *     <li>{@code "repeat"}: {@code "none"} (default), {@code "daily"} (next local midnight), {@code "weekly"} (next
 *     Monday), a cooldown such as {@code "2h"} or {@code "1d 12h"} counted from completion (also written
 *     {@code {"cooldown": "2h"}}), or {@code {"schedule": "0 18 * * FRI"}}: the next time a {@link CronSchedule}
 *     fires after completion.</li>
 *     <li>{@code "max_completions"}: how often the quest can be done; 0 (default) is unlimited for repeating quests.</li>
 *     <li>{@code "time_limit"}: a duration from the moment the quest becomes active. A quest not completed in time
 *     fails; a repeating quest starts over at its next reset.</li>
 *     <li>{@code "available_from"} and {@code "available_until"}: real dates for events, as {@code "2026-12-24"},
 *     {@code "2026-12-24T18:00"} (server time zone) or with an offset ({@code "2026-12-24T18:00Z"}). A date alone
 *     for {@code available_until} includes that whole day. Outside the window the quest is locked; a started quest
 *     that is not completed by the end fails.</li>
 *     <li>{@code "available"}: a repeating window, {@code {"schedule": "0 18 * * FRI", "for": "4h"}}: the quest is
 *     available for the given time each time the schedule fires and locked otherwise, keeping its progress. It
 *     combines with {@code available_from}/{@code available_until}.</li>
 *     <li>{@code "fail_on"}: {@code "death"}, {@code "logout"} and/or Arc actions such as
 *     {@code {"action": "arc:on_hurt_entity", "conditions": [...]}}; an active quest fails when one happens.</li>
 * </ul>
 * A repeating quest only starts over after its rewards are claimed (or it failed), so no reward is lost.
 */
public record QuestTiming(Repeat repeat, long cooldownMillis, @Nullable CronSchedule schedule, int maxCompletions,
                          long timeLimitMillis, long availableFrom, long availableUntil,
                          @Nullable CronSchedule windowSchedule, long windowMillis,
                          Set<FailTrigger> failOn, List<IAction> failActions) {

    public static final QuestTiming NONE = new QuestTiming(Repeat.NONE, 0, 0, 0);

    private static final Pattern DURATION_PART = Pattern.compile("(\\d+)\\s*(ms|s|m|h|d|w)");
    /** An ISO date, optionally followed by a time, optionally followed by an offset ({@code Z} or {@code +01:00}). */
    private static final DateTimeFormatter DATE_OR_DATE_TIME = new DateTimeFormatterBuilder()
            .parseCaseInsensitive()
            .append(DateTimeFormatter.ISO_LOCAL_DATE)
            .optionalStart()
            .appendLiteral('T')
            .append(DateTimeFormatter.ISO_LOCAL_TIME)
            .optionalStart()
            .appendOffsetId()
            .optionalEnd()
            .optionalEnd()
            .toFormatter(Locale.ROOT);

    public enum Repeat { NONE, COOLDOWN, DAILY, WEEKLY, SCHEDULE }

    /** Events that fail an active quest. */
    public enum FailTrigger { DEATH, LOGOUT }

    public QuestTiming {
        failOn = failOn.isEmpty() ? Set.of() : Set.copyOf(failOn);
        failActions = List.copyOf(failActions);
        if (repeat == Repeat.SCHEDULE && schedule == null) {
            throw new IllegalArgumentException("A scheduled repeat needs a schedule");
        }
    }

    /** Repeat and time limit only, without an availability window or fail triggers. */
    public QuestTiming(Repeat repeat, long cooldownMillis, int maxCompletions, long timeLimitMillis) {
        this(repeat, cooldownMillis, maxCompletions, timeLimitMillis, 0, 0, Set.of());
    }

    /** Without schedules or Arc fail actions. */
    public QuestTiming(Repeat repeat, long cooldownMillis, int maxCompletions, long timeLimitMillis,
                       long availableFrom, long availableUntil, Set<FailTrigger> failOn) {
        this(repeat, cooldownMillis, null, maxCompletions, timeLimitMillis, availableFrom, availableUntil, null, 0,
                failOn, List.of());
    }

    /** Whether the quest has an {@code available_from} or {@code available_until} date, or a scheduled window. */
    public boolean windowed() {
        return availableFrom > 0 || availableUntil > 0 || windowSchedule != null;
    }

    /** Whether {@code now} lies inside the availability window (always true without one), in the server's zone. */
    public boolean isOpen(long now) {
        return isOpen(now, ZoneId.systemDefault());
    }

    /** Whether {@code now} lies inside the date window and, with a scheduled window, inside one of its periods. */
    public boolean isOpen(long now, ZoneId zone) {
        if (now < availableFrom || availableUntil > 0 && now >= availableUntil) {
            return false;
        }
        if (windowSchedule == null) {
            return true;
        }
        long start = windowSchedule.previousAtOrBefore(now, zone);
        return start != Long.MIN_VALUE && now < start + windowMillis;
    }

    /** When the quest next becomes available after {@code now} while it is closed, or 0 if it never does again. */
    public long nextOpening(long now, ZoneId zone) {
        long candidate = Math.max(now, availableFrom);
        if (windowSchedule != null && !isOpen(candidate, zone)) {
            candidate = windowSchedule.nextAfter(candidate, zone);
        }
        if (candidate == Long.MAX_VALUE || availableUntil > 0 && candidate >= availableUntil) {
            return 0;
        }
        return candidate;
    }

    /** When the current open period ends, or 0 when it does not (or the quest is closed). */
    public long windowEnd(long now, ZoneId zone) {
        if (!isOpen(now, zone)) {
            return 0;
        }
        long end = availableUntil > 0 ? availableUntil : Long.MAX_VALUE;
        if (windowSchedule != null) {
            end = Math.min(end, windowSchedule.previousAtOrBefore(now, zone) + windowMillis);
        }
        return end == Long.MAX_VALUE ? 0 : end;
    }

    public boolean failsOn(FailTrigger trigger) {
        return failOn.contains(trigger);
    }

    /** Whether the quest fails on any event: death, logout or an Arc action. */
    public boolean hasFailTriggers() {
        return !failOn.isEmpty() || !failActions.isEmpty();
    }

    public boolean repeats() {
        return repeat != Repeat.NONE;
    }

    public boolean timed() {
        return timeLimitMillis > 0;
    }

    public boolean isNone() {
        return !repeats() && !timed() && !windowed() && !hasFailTriggers();
    }

    /** Whether another round is allowed after {@code completions} completions. */
    public boolean canRepeat(int completions) {
        return repeats() && (maxCompletions <= 0 || completions < maxCompletions);
    }

    /** The moment a quest finished (completed or failed) at {@code finishedAt} starts over. */
    public long nextReset(long finishedAt, ZoneId zone) {
        ZonedDateTime finished = Instant.ofEpochMilli(finishedAt).atZone(zone);
        return switch (repeat) {
            case NONE -> Long.MAX_VALUE;
            case COOLDOWN -> finishedAt + cooldownMillis;
            case DAILY -> finished.toLocalDate().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli();
            case WEEKLY -> {
                LocalDate monday = finished.toLocalDate().with(TemporalAdjusters.next(DayOfWeek.MONDAY));
                yield monday.atStartOfDay(zone).toInstant().toEpochMilli();
            }
            case SCHEDULE -> schedule.nextAfter(finishedAt, zone);
        };
    }

    /** Parses timing without Arc {@code fail_on} actions (which need the quest id). */
    public static QuestTiming parse(JsonObject json) {
        return parse(json, null);
    }

    /**
     * Parses a quest's timing fields. {@code quest} is needed for Arc actions in {@code fail_on}; without it they are
     * rejected.
     */
    public static QuestTiming parse(JsonObject json, @Nullable Identifier quest) {
        Repeat repeat = Repeat.NONE;
        long cooldown = 0;
        CronSchedule schedule = null;
        if (json.has("repeat")) {
            JsonElement raw = json.get("repeat");
            if (raw.isJsonObject() && raw.getAsJsonObject().has("schedule")) {
                repeat = Repeat.SCHEDULE;
                schedule = parseSchedule(GsonHelper.getAsString(raw.getAsJsonObject(), "schedule"), "repeat.schedule");
            } else {
                String value = raw.isJsonObject()
                        ? GsonHelper.getAsString(raw.getAsJsonObject(), "cooldown")
                        : GsonHelper.convertToString(raw, "repeat").trim().toLowerCase(Locale.ROOT);
                switch (value) {
                    case "none", "" -> repeat = Repeat.NONE;
                    case "daily" -> repeat = Repeat.DAILY;
                    case "weekly" -> repeat = Repeat.WEEKLY;
                    default -> {
                        repeat = Repeat.COOLDOWN;
                        cooldown = parseDuration(value, "repeat");
                    }
                }
            }
        }
        int max = GsonHelper.getAsInt(json, "max_completions", 0);
        if (max < 0) {
            throw new JsonParseException("'max_completions' must be 0 (unlimited) or more");
        }
        long limit = json.has("time_limit") ? parseDuration(GsonHelper.getAsString(json, "time_limit"), "time_limit") : 0;
        ZoneId zone = ZoneId.systemDefault();
        long from = json.has("available_from") ? parseDate(GsonHelper.getAsString(json, "available_from"), "available_from", false, zone) : 0;
        long until = json.has("available_until") ? parseDate(GsonHelper.getAsString(json, "available_until"), "available_until", true, zone) : 0;
        if (from > 0 && until > 0 && until <= from) {
            throw new JsonParseException("'available_until' must be after 'available_from'");
        }
        CronSchedule windowSchedule = null;
        long windowMillis = 0;
        if (json.has("available")) {
            JsonObject available = GsonHelper.getAsJsonObject(json, "available");
            windowSchedule = parseSchedule(GsonHelper.getAsString(available, "schedule"), "available.schedule");
            if (!available.has("for")) {
                throw new JsonParseException("'available' needs 'for', how long each window lasts, like \"4h\"");
            }
            windowMillis = parseDuration(GsonHelper.getAsString(available, "for"), "available.for");
        }
        Set<FailTrigger> failOn = EnumSet.noneOf(FailTrigger.class);
        List<IAction> failActions = new ArrayList<>();
        if (json.has("fail_on")) {
            JsonElement raw = json.get("fail_on");
            Iterable<JsonElement> entries = raw.isJsonArray() ? raw.getAsJsonArray() : List.of(raw);
            for (JsonElement entry : entries) {
                if (entry.isJsonObject()) {
                    if (quest == null) {
                        throw new JsonParseException("Arc actions in 'fail_on' need a quest");
                    }
                    failActions.add(EventObjectiveParser.parseFailAction(quest, failActions.size(), entry.getAsJsonObject()));
                    continue;
                }
                String name = GsonHelper.convertToString(entry, "fail_on").trim().toUpperCase(Locale.ROOT);
                try {
                    failOn.add(FailTrigger.valueOf(name));
                } catch (IllegalArgumentException e) {
                    throw new JsonParseException("'fail_on' must be death, logout or an Arc action like {\"action\": \"arc:on_hurt_entity\"}, not '"
                            + entry.getAsString() + "'");
                }
            }
        }
        QuestTiming timing = new QuestTiming(repeat, cooldown, schedule, max, limit, from, until, windowSchedule,
                windowMillis, failOn, failActions);
        return timing.isNone() && max == 0 ? NONE : timing;
    }

    private static CronSchedule parseSchedule(String text, String field) {
        try {
            return CronSchedule.parse(text);
        } catch (IllegalArgumentException e) {
            throw new JsonParseException("'" + field + "': " + e.getMessage());
        }
    }

    /**
     * Parses an ISO date or date-time into epoch milliseconds. Times without an offset use {@code zone}. A date alone
     * means the start of that day, or the start of the next day when {@code endOfDay} is set.
     */
    public static long parseDate(String text, String field, boolean endOfDay, ZoneId zone) {
        TemporalAccessor parsed;
        try {
            parsed = DATE_OR_DATE_TIME.parseBest(text.trim(), OffsetDateTime::from, LocalDateTime::from, LocalDate::from);
        } catch (DateTimeParseException e) {
            throw new JsonParseException("'" + field + "' must be a date like 2026-12-24 or 2026-12-24T18:00, not '" + text + "'");
        }
        return switch (parsed) {
            case OffsetDateTime offset -> offset.toInstant().toEpochMilli();
            case LocalDateTime local -> local.atZone(zone).toInstant().toEpochMilli();
            case LocalDate date -> (endOfDay ? date.plusDays(1) : date).atStartOfDay(zone).toInstant().toEpochMilli();
            default -> throw new IllegalStateException("parseBest returned " + parsed);
        };
    }

    /** Parses {@code "90s"}, {@code "2h 30m"}, {@code "1d"} or {@code "1w"} into milliseconds. */
    public static long parseDuration(String text, String field) {
        String trimmed = text.trim().toLowerCase(Locale.ROOT);
        Matcher matcher = DURATION_PART.matcher(trimmed);
        long total = 0;
        int end = 0;
        while (matcher.find()) {
            if (!trimmed.substring(end, matcher.start()).isBlank()) {
                break;
            }
            long amount = Long.parseLong(matcher.group(1));
            total += amount * switch (matcher.group(2)) {
                case "ms" -> 1L;
                case "s" -> 1000L;
                case "m" -> 60_000L;
                case "h" -> 3_600_000L;
                case "d" -> 86_400_000L;
                default -> 604_800_000L;
            };
            end = matcher.end();
        }
        if (end == 0 || !trimmed.substring(end).isBlank() || total <= 0) {
            throw new JsonParseException("'" + field + "' must be a duration like 30m, 2h or 1d 12h, not '" + text + "'");
        }
        return total;
    }
}
