package com.daqem.questlines.importer.ftb;

import com.daqem.questlines.book.parse.RichText;
import com.daqem.questlines.importer.ImportReport;
import com.daqem.questlines.importer.ImportValidator;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads the text of FTB objects: from the lang files in the primary locale, or from the legacy inline fields, and
 * converts it to Questlines text. Records the text of every other locale for the lang files.
 */
final class FtbLocalizedText {

    private static final Pattern TRANSLATE_KEY = Pattern.compile("\\{([a-zA-Z0-9_.-]+)}");

    private final FtbPack pack;
    private final ImportValidator validator;
    private final ImportReport report;
    private final String primaryLocale;
    private final Map<String, Map<String, String>> lang = new TreeMap<>();

    /**
     * An FTB object whose text is read: its lang key type ({@code quest}, {@code chapter}...), its hex id and its NBT,
     * which holds the legacy inline text.
     */
    record Owner(String type, String hex, JsonObject nbt) {
        String source() {
            return type + " " + hex;
        }
    }

    FtbLocalizedText(FtbPack pack, ImportValidator validator, ImportReport report) {
        this.pack = pack;
        this.validator = validator;
        this.report = report;
        String fallback = Nbt.str(pack.data, "fallback_locale");
        String primary = fallback.isEmpty() ? "en_us" : fallback.toLowerCase(Locale.ROOT);
        if (!pack.lang.isEmpty() && !pack.lang.containsKey(primary)) {
            primary = pack.lang.containsKey("en_us") ? "en_us" : pack.lang.keySet().iterator().next();
        }
        this.primaryLocale = primary;
    }

    /** The locale of the inline text. */
    String primaryLocale() {
        return primaryLocale;
    }

    /** The lang files to write: every locale's text by Questlines lang key. */
    Map<String, Map<String, String>> lang() {
        return lang;
    }

    /** The primary locale's text for a key, or the legacy inline field. */
    @Nullable JsonElement raw(Owner owner, String key, String inlineField) {
        String langKey = owner.type() + "." + owner.hex() + "." + key;
        Map<String, JsonElement> table = pack.lang.get(primaryLocale);
        JsonElement value = table == null ? null : table.get(langKey);
        if (value == null) {
            for (Map<String, JsonElement> other : pack.lang.values()) {
                value = other.get(langKey);
                if (value != null) {
                    break;
                }
            }
        }
        JsonObject nbt = owner.nbt();
        if (value == null && nbt.has(inlineField)) {
            value = nbt.get(inlineField);
        }
        if (value == null && nbt.has("translate") && nbt.get("translate").isJsonObject()) {
            // Inline translations of reward table rewards: {locale: "en_us", translate: {title: "..."}}
            value = nbt.getAsJsonObject("translate").get(key);
        }
        return value;
    }

    /** The plain title ids are made from: English when the pack has it, so ids stay readable ASCII. */
    String plainTitle(Owner owner) {
        Map<String, JsonElement> english = pack.lang.get("en_us");
        JsonElement value = english == null ? null : english.get(owner.type() + "." + owner.hex() + ".title");
        if (value == null) {
            value = raw(owner, "title", "title");
        }
        return value != null && value.isJsonPrimitive() ? FtbText.plain(value.getAsString()) : "";
    }

    /** Single-line text: a Markdown string or a JSON component, validated. */
    @Nullable JsonElement single(Owner owner, String key, String inlineField, String target, @Nullable String langKey) {
        JsonElement value = raw(owner, key, inlineField);
        if (value == null) {
            return null;
        }
        String raw = value.isJsonArray() ? joinLines(value.getAsJsonArray()) : value.getAsString();
        if (raw.isEmpty()) {
            return null;
        }
        if (langKey != null) {
            translations(owner, key, langKey);
        }
        return convert(raw, owner.source(), target);
    }

    /** One FTB text as Questlines text: a translation component, a Markdown string, or a validated component. */
    JsonElement convert(String raw, String source, String target) {
        String translationKey = translationKey(raw);
        JsonElement text;
        if (translationKey != null) {
            JsonObject component = new JsonObject();
            component.addProperty("translate", translationKey);
            text = component;
        } else {
            text = FtbText.text(raw);
        }
        if (!text.isJsonPrimitive()) {
            String error = validator.text(text);
            if (error != null) {
                report.approximated(source, target, "text", "Formatting dropped: " + error);
                return new JsonPrimitive(FtbText.escape(FtbText.plain(raw)));
            }
        }
        return text;
    }

    /** The key of text that is only a translation key, such as {@code {item.minecraft.stone}}, or null. */
    private static @Nullable String translationKey(String raw) {
        String trimmed = raw.trim();
        Matcher translate = TRANSLATE_KEY.matcher(trimmed);
        return translate.matches() && !trimmed.startsWith("{@") && !trimmed.startsWith("{image:") ? translate.group(1) : null;
    }

    /** Multi-line text: one string with line breaks, or a list when a line needs a JSON component. */
    @Nullable JsonElement multi(Owner owner, String key, String inlineField, String target, String langKey) {
        JsonElement value = raw(owner, key, inlineField);
        if (value == null) {
            return null;
        }
        List<JsonElement> lines = new ArrayList<>();
        for (String raw : rawLines(value)) {
            JsonElement line = line(raw, owner, key, target);
            if (line != null) {
                lines.add(line);
            }
        }
        trimBlankLines(lines);
        if (lines.isEmpty()) {
            return null;
        }
        translations(owner, key, langKey);
        if (lines.stream().allMatch(JsonElement::isJsonPrimitive)) {
            List<String> strings = lines.stream().map(JsonElement::getAsString).toList();
            return new JsonPrimitive(String.join("\n", strings));
        }
        JsonArray array = new JsonArray();
        lines.forEach(array::add);
        return array;
    }

    private static List<String> rawLines(JsonElement value) {
        List<String> rawLines = new ArrayList<>();
        if (value.isJsonArray()) {
            value.getAsJsonArray().forEach(line -> rawLines.add(line.isJsonPrimitive() ? line.getAsString() : line.toString()));
        } else {
            rawLines.addAll(List.of(value.getAsString().split("\n", -1)));
        }
        return rawLines;
    }

    /** One line of multi-line text, or null when it is dropped. */
    private @Nullable JsonElement line(String raw, Owner owner, String key, String target) {
        if (translationKey(raw) != null) {
            return convert(raw, owner.source(), target);
        }
        FtbText.Line line = FtbText.line(raw);
        if (line.dropped() != null) {
            report.unmapped(owner.source(), target, key, "Dropped " + line.dropped() + ": quest text has no images yet");
            return null;
        }
        JsonElement text = line.text();
        if (!text.isJsonPrimitive()) {
            String error = validator.text(text);
            if (error != null) {
                report.approximated(owner.source(), target, key, "Line kept as plain text: " + error);
                text = new JsonPrimitive(FtbText.escape(FtbText.plain(raw)));
            }
        }
        return text;
    }

    private static void trimBlankLines(List<JsonElement> lines) {
        while (!lines.isEmpty() && isBlank(lines.getLast())) {
            lines.removeLast();
        }
        while (!lines.isEmpty() && isBlank(lines.getFirst())) {
            lines.removeFirst();
        }
    }

    private static boolean isBlank(JsonElement line) {
        return line.isJsonPrimitive() && line.getAsString().isBlank();
    }

    private static String joinLines(JsonArray lines) {
        List<String> parts = new ArrayList<>();
        lines.forEach(line -> parts.add(line.getAsString()));
        return String.join("\n", parts);
    }

    /** Records the text of every locale under the Questlines derived key, for the lang files. */
    void translations(Owner owner, String key, String langKey) {
        if (pack.lang.size() < 2) {
            return;
        }
        boolean markdown = RichText.isMultiLineKey(langKey);
        pack.lang.forEach((locale, table) -> {
            JsonElement value = table.get(owner.type() + "." + owner.hex() + "." + key);
            if (value == null) {
                return;
            }
            String text = langText(value.isJsonArray() ? joinLines(value.getAsJsonArray()) : value.getAsString(), markdown);
            if (text != null) {
                lang.computeIfAbsent(locale, ignored -> new TreeMap<>()).put(langKey, text);
            }
        });
    }

    /** One locale's text as a lang file value, or null when it is a translation key or a JSON component. */
    private static @Nullable String langText(String raw, boolean markdown) {
        List<String> kept = new ArrayList<>();
        for (String line : raw.split("\n", -1)) {
            String trimmed = line.trim();
            if (TRANSLATE_KEY.matcher(trimmed).matches() || (trimmed.startsWith("{") && trimmed.endsWith("}") && trimmed.contains("\""))) {
                // Text that is a translation key or a JSON component: the inline text already carries it.
                return null;
            }
            if (trimmed.startsWith("{image:")) {
                continue;
            }
            if (trimmed.equalsIgnoreCase("{@pagebreak}")) {
                kept.add(FtbText.PAGE_BREAK);
            } else {
                // The book renders translated descriptions as Markdown, so escape it there like inline text.
                kept.add(markdown ? FtbText.escape(FtbText.legacy(line)) : FtbText.legacy(line));
            }
        }
        return String.join("\n", kept).strip();
    }
}
