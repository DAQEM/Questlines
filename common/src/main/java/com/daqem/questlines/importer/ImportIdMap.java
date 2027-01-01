package com.daqem.questlines.importer;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Which Questlines object each source object became, saved after a book import (see
 * {@code config/questlines/import/<importer>-<namespace>-ids.json}). Progress imports read it to translate source ids,
 * and a later book import reuses its ids so re-importing an edited book keeps quest ids, and thus player progress,
 * stable. Source ids are opaque strings (FTB Quests uses 16 digit hex ids).
 */
public final class ImportIdMap {

    /** An objective: the quest it belongs to, its id there and its target count. */
    public record ObjectiveRef(String quest, String objective, int count) {
    }

    public final String importer;
    public final String namespace;
    /** Source id to questline id ({@code ns:path}). */
    public final Map<String, String> questlines = new TreeMap<>();
    /** Source id to category id. */
    public final Map<String, String> categories = new TreeMap<>();
    /** Source id to reward table id. */
    public final Map<String, String> rewardTables = new TreeMap<>();
    /** Source id to quest id. */
    public final Map<String, String> quests = new TreeMap<>();
    /** Source task id to objective. */
    public final Map<String, ObjectiveRef> objectives = new TreeMap<>();
    /** Source reward id to the quest that holds it. */
    public final Map<String, String> rewards = new TreeMap<>();
    /** Book documents this import wrote, so a re-import can remove the ones that no longer exist. */
    public final List<String> documents = new ArrayList<>();
    /** Other files this import wrote below the book folder (lang files), relative to it. */
    public final List<String> files = new ArrayList<>();

    public ImportIdMap(String importer, String namespace) {
        this.importer = importer;
        this.namespace = namespace;
    }

    /** The objectives of a quest, by source task id, in insertion order. */
    public Map<String, ObjectiveRef> objectivesOf(String quest) {
        Map<String, ObjectiveRef> result = new LinkedHashMap<>();
        objectives.forEach((source, ref) -> {
            if (ref.quest().equals(quest)) {
                result.put(source, ref);
            }
        });
        return result;
    }

    /** Source reward ids of a quest. */
    public List<String> rewardsOf(String quest) {
        List<String> result = new ArrayList<>();
        rewards.forEach((source, holder) -> {
            if (holder.equals(quest)) {
                result.add(source);
            }
        });
        return result;
    }

    public JsonObject toJson() {
        JsonObject json = new JsonObject();
        json.addProperty("importer", importer);
        json.addProperty("namespace", namespace);
        json.add("categories", map(categories));
        json.add("questlines", map(questlines));
        json.add("reward_tables", map(rewardTables));
        json.add("quests", map(quests));
        JsonObject objectiveJson = new JsonObject();
        objectives.forEach((source, ref) -> {
            JsonObject entry = new JsonObject();
            entry.addProperty("quest", ref.quest());
            entry.addProperty("objective", ref.objective());
            entry.addProperty("count", ref.count());
            objectiveJson.add(source, entry);
        });
        json.add("objectives", objectiveJson);
        json.add("rewards", map(rewards));
        json.add("documents", list(documents));
        json.add("files", list(files));
        return json;
    }

    public static ImportIdMap fromJson(JsonObject json) {
        ImportIdMap ids = new ImportIdMap(string(json, "importer"), string(json, "namespace"));
        read(json, "categories", ids.categories);
        read(json, "questlines", ids.questlines);
        read(json, "reward_tables", ids.rewardTables);
        read(json, "quests", ids.quests);
        read(json, "rewards", ids.rewards);
        if (json.has("objectives") && json.get("objectives").isJsonObject()) {
            json.getAsJsonObject("objectives").entrySet().forEach(entry -> {
                JsonObject ref = entry.getValue().getAsJsonObject();
                ids.objectives.put(entry.getKey(), new ObjectiveRef(string(ref, "quest"), string(ref, "objective"),
                        ref.has("count") ? ref.get("count").getAsInt() : 1));
            });
        }
        readList(json, "documents", ids.documents);
        readList(json, "files", ids.files);
        return ids;
    }

    /** {@code <importer>-<namespace>-ids.json} in {@code folder}. */
    public static Path file(Path folder, String importer, String namespace) {
        return folder.resolve(importer + "-" + namespace + "-ids.json");
    }

    public static @Nullable ImportIdMap load(Path file) throws IOException {
        if (!Files.isRegularFile(file)) {
            return null;
        }
        return fromJson(JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject());
    }

    public void save(Path file) throws IOException {
        Files.createDirectories(file.getParent());
        Path temp = Files.createTempFile(file.getParent(), ".ids-", ".tmp");
        try {
            Files.writeString(temp, new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create()
                    .toJson(toJson()) + "\n", StandardCharsets.UTF_8);
            Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private static JsonObject map(Map<String, String> map) {
        JsonObject json = new JsonObject();
        map.forEach(json::addProperty);
        return json;
    }

    private static JsonArray list(List<String> list) {
        JsonArray json = new JsonArray();
        list.forEach(json::add);
        return json;
    }

    private static String string(JsonObject json, String key) {
        return json.has(key) ? json.get(key).getAsString() : "";
    }

    private static void read(JsonObject json, String key, Map<String, String> into) {
        if (json.has(key) && json.get(key).isJsonObject()) {
            for (Map.Entry<String, JsonElement> entry : json.getAsJsonObject(key).entrySet()) {
                into.put(entry.getKey(), entry.getValue().getAsString());
            }
        }
    }

    private static void readList(JsonObject json, String key, List<String> into) {
        if (json.has(key) && json.get(key).isJsonArray()) {
            json.getAsJsonArray(key).forEach(element -> into.add(element.getAsString()));
        }
    }
}
