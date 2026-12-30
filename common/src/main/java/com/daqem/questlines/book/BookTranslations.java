package com.daqem.questlines.book;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.locale.Language;
import org.jetbrains.annotations.Nullable;

import java.util.*;

/**
 * Translations shipped with the quest book: {@code data/<ns>/questlines/lang/<code>.json|yaml} in data packs and
 * {@code config/questlines/book/<ns>/lang/<code>.json|yaml}. The server sends them to every client as Knot's
 * {@code questlines:book} server translation source, and the client adds them to its language, so a server-only pack
 * can still translate its quests.
 * Nested objects are flattened with dots, so YAML files can group keys.
 */
public final class BookTranslations {

    public static final BookTranslations EMPTY = new BookTranslations(Map.of());
    /** Path below a namespace's {@code questlines} folder that holds lang files. */
    public static final String FOLDER = "lang/";

    private static volatile BookTranslations current = EMPTY;

    /** Language code to key to text, sorted for stable output. */
    private final Map<String, Map<String, String>> languages;

    public BookTranslations(Map<String, Map<String, String>> languages) {
        Map<String, Map<String, String>> copy = new TreeMap<>();
        languages.forEach((code, entries) -> copy.put(code, Collections.unmodifiableMap(new TreeMap<>(entries))));
        this.languages = Collections.unmodifiableMap(copy);
    }

    public static BookTranslations current() {
        return current;
    }

    public static void set(BookTranslations translations) {
        current = translations;
    }

    /** Whether a translation key is known on the server, from a mod's or the game's language or the book's. */
    public static boolean known(String key) {
        return Language.getInstance().has(key) || current.has(key);
    }

    public Map<String, Map<String, String>> languages() {
        return languages;
    }

    public Map<String, String> language(String code) {
        return languages.getOrDefault(code, Map.of());
    }

    /** Whether any language of the book translates {@code key}. */
    public boolean has(String key) {
        for (Map<String, String> entries : languages.values()) {
            if (entries.containsKey(key)) {
                return true;
            }
        }
        return false;
    }

    public boolean isEmpty() {
        return languages.isEmpty();
    }

    /**
     * The language code of a book file path below a namespace ({@code lang/de_de.yaml} gives {@code de_de}), or null
     * when the path is not a lang file.
     */
    public static @Nullable String languageOf(String path) {
        if (!path.startsWith(FOLDER)) {
            return null;
        }
        String name = path.substring(FOLDER.length());
        int dot = name.lastIndexOf('.');
        String code = dot < 0 ? name : name.substring(0, dot);
        return code.matches("[a-z0-9_]+") ? code : null;
    }

    /** Adds the entries of a lang file to {@code into}, flattening nested objects with dots. */
    public static void flatten(JsonObject json, String prefix, Map<String, String> into) {
        for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
            String key = prefix.isEmpty() ? entry.getKey() : prefix + "." + entry.getKey();
            JsonElement value = entry.getValue();
            if (value.isJsonObject()) {
                flatten(value.getAsJsonObject(), key, into);
            } else if (value.isJsonPrimitive()) {
                into.put(key, value.getAsString());
            } else if (value.isJsonArray()) {
                // A list of lines, as YAML authors like to write descriptions.
                List<String> lines = new ArrayList<>();
                value.getAsJsonArray().forEach(line -> lines.add(line.isJsonPrimitive() ? line.getAsString() : line.toString()));
                into.put(key, String.join("\n", lines));
            }
        }
    }

    /**
     * Languages whose book translations lack keys the default language ({@code en_us}) has, as
     * {@code code -> missing keys}.
     */
    public Map<String, List<String>> incomplete() {
        Map<String, String> reference = language("en_us");
        Map<String, List<String>> missing = new TreeMap<>();
        languages.forEach((code, entries) -> {
            if (code.equals("en_us")) {
                return;
            }
            List<String> keys = reference.keySet().stream().filter(key -> !entries.containsKey(key)).toList();
            if (!keys.isEmpty()) {
                missing.put(code, keys);
            }
        });
        return missing;
    }
}
