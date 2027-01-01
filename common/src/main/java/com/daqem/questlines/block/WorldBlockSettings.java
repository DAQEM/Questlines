package com.daqem.questlines.block;

import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * The settings of each world block: their keys, kinds, choices and defaults, and the validation shared by the
 * configuration screen, {@code /questlines block} and the server. Values are stored as strings in the block entity.
 */
public final class WorldBlockSettings {

    public enum Kind {
        /** A quest id. */
        QUEST,
        /** A questline id. */
        QUESTLINE,
        /** A stage name. */
        STAGE,
        /** An objective id within the block's quest. */
        OBJECTIVE,
        /** One of a fixed list of values. */
        CHOICE,
        /** A whole number in a range. */
        NUMBER
    }

    /**
     * One setting.
     *
     * @param defaultValue the value used when the setting was never set; empty for "none"
     */
    public record Setting(String key, Kind kind, List<String> choices, int min, int max, String defaultValue) {

        static Setting of(String key, Kind kind) {
            return new Setting(key, kind, List.of(), 0, 0, "");
        }

        static Setting choice(String key, String... choices) {
            return new Setting(key, Kind.CHOICE, List.of(choices), 0, 0, choices[0]);
        }

        static Setting number(String key, int min, int max, int defaultValue) {
            return new Setting(key, Kind.NUMBER, List.of(), min, max, Integer.toString(defaultValue));
        }

        /**
         * Checks a value and returns it in its stored form (trimmed, lowercase for choices), or throws
         * {@link IllegalArgumentException} with a readable reason. An empty value clears optional settings.
         */
        public String normalize(String raw) {
            String value = raw == null ? "" : raw.trim();
            switch (kind) {
                case QUEST, QUESTLINE -> {
                    if (value.isEmpty()) {
                        return "";
                    }
                    if (Identifier.tryParse(value) == null) {
                        throw new IllegalArgumentException("'" + value + "' is not a valid id");
                    }
                    return value.contains(":") ? value : "minecraft:" + value;
                }
                case STAGE -> {
                    if (!value.isEmpty() && !STAGE.matcher(value).matches()) {
                        throw new IllegalArgumentException("'" + value + "' is not a valid stage name");
                    }
                    return value;
                }
                case OBJECTIVE -> {
                    if (!value.isEmpty() && !OBJECTIVE_ID.matcher(value).matches()) {
                        throw new IllegalArgumentException("'" + value + "' is not a valid objective id");
                    }
                    return value;
                }
                case CHOICE -> {
                    String lower = value.toLowerCase(Locale.ROOT);
                    if (!choices.contains(lower)) {
                        throw new IllegalArgumentException("'" + value + "' must be one of " + String.join(", ", choices));
                    }
                    return lower;
                }
                case NUMBER -> {
                    int number;
                    try {
                        number = Integer.parseInt(value);
                    } catch (NumberFormatException e) {
                        throw new IllegalArgumentException("'" + value + "' is not a number");
                    }
                    if (number < min || number > max) {
                        throw new IllegalArgumentException(key + " must be between " + min + " and " + max);
                    }
                    return Integer.toString(number);
                }
            }
            return value;
        }
    }

    /** Same rule as {@link com.daqem.questlines.engine.Stages#NAME}, kept here so this class has no game state. */
    private static final Pattern STAGE = Pattern.compile("[a-z0-9_.:/-]{1,64}");
    private static final Pattern OBJECTIVE_ID = Pattern.compile("[a-z0-9_.-]{1,64}");

    public static final String MODE = "mode";
    public static final String QUESTLINE = "questline";
    public static final String QUEST = "quest";
    public static final String BINDING = "binding";
    public static final String WIDTH = "width";
    public static final String HEIGHT = "height";
    public static final String REQUIREMENT = "requirement";
    public static final String STAGE_KEY = "stage";
    public static final String TARGET = "target";
    public static final String RADIUS = "radius";
    public static final String OBJECTIVE = "objective";

    /** Quest Board {@link #MODE}: one questline, or the repeating quests. */
    public static final String MODE_QUESTLINE = "questline";
    public static final String MODE_DAILY = "daily";
    /** Quest Detector {@link #MODE}: redstone while the quest is completed, or a pulse completes an objective. */
    public static final String MODE_SIGNAL = "signal";
    public static final String MODE_TRIGGER = "trigger";
    /** Submission Station {@link #BINDING}: hand-ins for its owner, or for the owner's team. */
    public static final String BINDING_PLAYER = "player";
    public static final String BINDING_TEAM = "team";
    /** Quest Barrier {@link #REQUIREMENT}: a completed quest or a held stage. Also the prefix of {@link #barrierKey}. */
    public static final String REQUIREMENT_QUEST = "quest";
    public static final String REQUIREMENT_STAGE = "stage";
    /** Quest Detector {@link #TARGET}: the block's owner, or the nearest player in {@link #RADIUS}. */
    public static final String TARGET_OWNER = "owner";
    public static final String TARGET_NEAREST = "nearest";

    public static final List<Setting> BOARD = List.of(
            Setting.choice(MODE, MODE_QUESTLINE, MODE_DAILY),
            Setting.of(QUESTLINE, Kind.QUESTLINE));
    public static final List<Setting> STATION = List.of(
            Setting.choice(BINDING, BINDING_PLAYER, BINDING_TEAM));
    public static final List<Setting> DISPLAY = List.of(
            Setting.of(QUEST, Kind.QUEST),
            Setting.number(WIDTH, 1, 4, 1),
            Setting.number(HEIGHT, 1, 4, 1));
    public static final List<Setting> BARRIER = List.of(
            Setting.choice(REQUIREMENT, REQUIREMENT_QUEST, REQUIREMENT_STAGE),
            Setting.of(QUEST, Kind.QUEST),
            Setting.of(STAGE_KEY, Kind.STAGE));
    public static final List<Setting> DETECTOR = List.of(
            Setting.of(QUEST, Kind.QUEST),
            Setting.choice(TARGET, TARGET_OWNER, TARGET_NEAREST),
            Setting.number(RADIUS, 1, 32, 8),
            Setting.choice(MODE, MODE_SIGNAL, MODE_TRIGGER),
            Setting.of(OBJECTIVE, Kind.OBJECTIVE));

    private WorldBlockSettings() {
    }

    public static @Nullable Setting find(List<Setting> settings, String key) {
        for (Setting setting : settings) {
            if (setting.key().equals(key)) {
                return setting;
            }
        }
        return null;
    }

    /**
     * Validates a batch of changes against the settings and returns them normalized, or throws
     * {@link IllegalArgumentException} naming the first bad key. Nothing is applied when one value is wrong.
     */
    public static Map<String, String> normalize(List<Setting> settings, Map<String, String> changes) {
        Map<String, String> out = new TreeMap<>();
        for (Map.Entry<String, String> change : changes.entrySet()) {
            Setting setting = find(settings, change.getKey());
            if (setting == null) {
                throw new IllegalArgumentException("Unknown setting '" + change.getKey() + "'");
            }
            out.put(setting.key(), setting.normalize(change.getValue()));
        }
        return out;
    }

    /** The stored value of a setting, or its default. */
    public static String value(List<Setting> settings, Map<String, String> stored, String key) {
        String value = stored.get(key);
        if (value != null && !value.isEmpty()) {
            return value;
        }
        Setting setting = find(settings, key);
        return setting == null ? "" : setting.defaultValue();
    }

    /** The barrier key a player needs to pass: {@code quest:<id>} or {@code stage:<name>}, or null when unset. */
    public static @Nullable String barrierKey(Map<String, String> stored) {
        String requirement = value(BARRIER, stored, REQUIREMENT);
        String target = value(BARRIER, stored, requirement.equals(REQUIREMENT_STAGE) ? STAGE_KEY : QUEST);
        return target.isEmpty() ? null : requirement + ":" + target;
    }
}
