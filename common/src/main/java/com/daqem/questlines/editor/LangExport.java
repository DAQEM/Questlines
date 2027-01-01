package com.daqem.questlines.editor;

import com.daqem.questlines.book.parse.BookParser;
import com.daqem.questlines.book.parse.Definitions;
import com.daqem.questlines.book.parse.ParseContext;
import com.daqem.questlines.book.parse.RichText;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * {@code /questlines export lang}: a lang file with every text of the book under its derived key
 * ({@code quest.<ns>.<path>.title} and so on). Put it in {@code <ns>/lang/en_us.json} of the book (data pack or
 * config) and translate it to other languages; the server sends book lang files to clients, and a translated key
 * replaces the inline text. Missing titles get the prettified id the book shows. Titles are written as players see
 * them (Markdown rendered to its plain form); descriptions and completion texts keep their Markdown and {@code ---}
 * page breaks, which the quest book renders for every language. Reward titles are exported under
 * {@code quest.<ns>.<path>.reward.<index>.title} (choice options add {@code .option.<i>}, inline random entries
 * {@code .entry.<i>}) and reward table entries under {@code reward_table.<ns>.<path>.entry.<index>.title}.
 */
public final class LangExport {

    private LangExport() {
    }

    /** Keys and texts of all documents, grouped by document, then {@code existing} entries the documents lack. */
    public static Map<String, String> entries(Map<Identifier, JsonObject> documents, Map<String, String> existing) {
        Map<String, String> entries = new LinkedHashMap<>();
        documents.keySet().stream().sorted(Comparator.comparing(Identifier::toString)).forEach(id -> {
            JsonObject json = documents.get(id);
            String path = id.getPath();
            if (path.equals(BookParser.BOOK_FILE)) {
                put(entries, id, ParseContext.langKey("book", id, "title"), json.get("title"));
                if (json.has("categories") && json.get("categories").isJsonArray()) {
                    for (JsonElement element : json.getAsJsonArray("categories")) {
                        if (element.isJsonObject() && element.getAsJsonObject().has("id")) {
                            JsonObject category = element.getAsJsonObject();
                            String raw = category.get("id").getAsString();
                            Identifier categoryId = raw.contains(":") ? Identifier.tryParse(raw) : Identifier.tryBuild(id.getNamespace(), raw);
                            if (categoryId != null) {
                                title(entries, id, ParseContext.langKey("category", categoryId, "title"), category.get("title"), categoryId);
                            }
                        }
                    }
                }
            } else if (path.startsWith(BookParser.REWARD_TABLES_PREFIX)) {
                Identifier table = Identifier.fromNamespaceAndPath(id.getNamespace(), path.substring(BookParser.REWARD_TABLES_PREFIX.length()));
                title(entries, id, ParseContext.langKey("reward_table", table, "title"), json.get("title"), table);
                entryTitles(entries, id, BookParser.rewardTableEntryKey(table), Definitions.REWARD_TABLE.canonical(json, (old, field) -> {
                }));
            } else if (path.equals(BookParser.QUESTLINE_FILE) || path.endsWith("/" + BookParser.QUESTLINE_FILE)) {
                Identifier line = BookParser.questlineIdOf(id);
                title(entries, id, ParseContext.langKey("questline", line, "title"), json.get("title"), line);
                markdown(entries, ParseContext.langKey("questline", line, "description"), json.get("description"));
            } else {
                title(entries, id, ParseContext.langKey("quest", id, "title"), json.get("title"), id);
                put(entries, id, ParseContext.langKey("quest", id, "subtitle"), json.get("subtitle"));
                markdown(entries, ParseContext.langKey("quest", id, "description"), json.get("description"));
                markdown(entries, ParseContext.langKey("quest", id, "completion_text"), json.get("completion_text"));
                if (json.has("objectives") && json.get("objectives").isJsonArray()) {
                    JsonArray objectives = json.getAsJsonArray("objectives");
                    for (int i = 0; i < objectives.size(); i++) {
                        if (!objectives.get(i).isJsonObject()) {
                            continue;
                        }
                        JsonObject objective = objectives.get(i).getAsJsonObject();
                        String objectiveId = objective.has("id") && objective.get("id").isJsonPrimitive()
                                ? objective.get("id").getAsString() : String.valueOf(i);
                        put(entries, id, BookParser.objectiveKey(id, objectiveId), objective.get("title"));
                    }
                }
                if (json.has("rewards") && json.get("rewards").isJsonArray()) {
                    JsonArray rewards = json.getAsJsonArray("rewards");
                    for (int i = 0; i < rewards.size(); i++) {
                        if (rewards.get(i).isJsonObject()) {
                            rewardTitles(entries, id, BookParser.rewardKey(id, i), rewards.get(i).getAsJsonObject());
                        }
                    }
                }
            }
        });
        existing.forEach(entries::putIfAbsent);
        return entries;
    }

    /** Writes {@code <directory>/lang/en_us.json} and returns its path. */
    public static Path export(Path directory, Map<Identifier, JsonObject> documents, Map<String, String> existing) throws IOException {
        JsonObject json = new JsonObject();
        entries(documents, existing).forEach(json::addProperty);
        Path file = directory.resolve("lang").resolve("en_us.json");
        Files.createDirectories(file.getParent());
        Files.writeString(file, new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(json) + "\n");
        return file;
    }

    private static void title(Map<String, String> entries, Identifier document, String key, @Nullable JsonElement value, Identifier id) {
        if (!put(entries, document, key, value)) {
            entries.put(key, ParseContext.prettify(id.getPath()));
        }
    }

    /**
     * Adds the title of a reward that has one under {@code <key>.title}, and the titles of its choice options and
     * inline random entries (see {@link BookParser#rewardKey}).
     */
    private static void rewardTitles(Map<String, String> entries, Identifier document, String key, JsonObject source) {
        String type = source.has("type") && source.get("type").isJsonPrimitive()
                ? source.get("type").getAsString().toLowerCase(Locale.ROOT) : "";
        if (type.startsWith("questlines:")) {
            type = type.substring("questlines:".length());
        }
        // Read like the loader does: a choice's options may be under 'options', a random reward's under 'entries'.
        JsonObject reward = Definitions.canonical(Definitions.Kind.REWARD, type, source);
        put(entries, document, key + ".title", reward.get("title"));
        if (reward.has("table")) {
            return;
        }
        if (type.equals("choice")) {
            if (reward.has("rewards") && reward.get("rewards").isJsonArray()) {
                JsonArray options = reward.getAsJsonArray("rewards");
                for (int i = 0; i < options.size(); i++) {
                    if (options.get(i).isJsonObject()) {
                        rewardTitles(entries, document, key + ".option." + i, options.get(i).getAsJsonObject());
                    }
                }
            }
        } else if (type.equals("random")) {
            entryTitles(entries, document, key + ".entry", reward);
        }
    }

    /** Titles of the {@code rewards} of a reward table or random reward, read with its fields, as {@code <base>.<i>}. */
    private static void entryTitles(Map<String, String> entries, Identifier document, String base, JsonObject json) {
        if (!json.has("rewards") || !json.get("rewards").isJsonArray()) {
            return;
        }
        JsonArray array = json.getAsJsonArray("rewards");
        for (int i = 0; i < array.size(); i++) {
            if (!array.get(i).isJsonObject()) {
                continue;
            }
            JsonObject entry = array.get(i).getAsJsonObject();
            JsonObject reward = entry.has("reward") && entry.get("reward").isJsonObject() ? entry.getAsJsonObject("reward") : entry;
            rewardTitles(entries, document, base + "." + i, reward);
        }
    }

    /**
     * Adds a multi-line text as its Markdown source (a string, or a list of lines joined with line breaks): the quest
     * book renders translated descriptions as Markdown, with {@code ---} page breaks. JSON text components are left out.
     */
    private static void markdown(Map<String, String> entries, String key, @Nullable JsonElement value) {
        if (value == null || value.isJsonNull()) {
            return;
        }
        String text = null;
        if (value.isJsonPrimitive()) {
            text = value.getAsString();
        } else if (value.isJsonArray() && value.getAsJsonArray().asList().stream().allMatch(JsonElement::isJsonPrimitive)) {
            List<String> lines = new ArrayList<>();
            value.getAsJsonArray().forEach(line -> lines.add(line.getAsString()));
            text = String.join("\n", lines);
        }
        if (text != null && !text.isBlank()) {
            entries.put(key, text);
        }
    }

    /** Adds plain text (a string, or a list of lines); JSON text components are left out. */
    private static boolean put(Map<String, String> entries, Identifier document, String key, @Nullable JsonElement value) {
        String text = text(value, document);
        if (text == null || text.isBlank()) {
            return false;
        }
        entries.put(key, text);
        return true;
    }

    static @Nullable String text(@Nullable JsonElement value, Identifier document) {
        if (value == null || value.isJsonNull()) {
            return null;
        }
        if (value.isJsonPrimitive()) {
            StringBuilder lines = new StringBuilder();
            for (String line : value.getAsString().split("\n", -1)) {
                if (!lines.isEmpty()) {
                    lines.append('\n');
                }
                lines.append(plain(line, document));
            }
            return lines.toString();
        }
        if (value.isJsonArray()) {
            StringBuilder lines = new StringBuilder();
            for (JsonElement line : value.getAsJsonArray()) {
                if (!line.isJsonPrimitive()) {
                    return null;
                }
                if (!lines.isEmpty()) {
                    lines.append('\n');
                }
                lines.append(plain(line.getAsString(), document));
            }
            return lines.toString();
        }
        return null;
    }

    private static String plain(String markdown, Identifier document) {
        return RichText.parse(markdown, document).getString();
    }
}
