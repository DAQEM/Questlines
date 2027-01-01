package com.daqem.questlines.book.parse;

import com.daqem.questlines.api.EditableType;
import com.daqem.questlines.book.AcceptMode;
import com.daqem.questlines.book.ClaimMode;
import com.daqem.questlines.book.ObjectiveOrder;
import com.daqem.questlines.book.ProgressScope;
import com.daqem.questlines.book.QuestShape;
import com.daqem.questlines.book.Requirement;
import com.daqem.questlines.book.Visibility;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentSkipListMap;

/**
 * The fields of every document type, shared by the loader, the editor and offline tools: quests, questlines and
 * decorations here, objective and reward types in {@link ObjectiveTypes} and {@link RewardTypes}, where each is
 * registered together with its parser. The editor's catalog and the exported schema and docs are made from them.
 */
public final class Definitions {
    /** The groups of the catalog, by {@link Enum#name()}. {@link ArcCatalog} adds its own groups next to them. */
    public enum Kind { QUEST, OBJECTIVE, REWARD, DECORATION, LINE }

    /** Quest, questline and decoration types, by kind; objective and reward types live with their parsers. */
    private static final Map<Kind, Map<String, EditableType>> DOCUMENTS = new EnumMap<>(Kind.class);
    private static final String COMMON = " title icon:item";

    /** A reward table file ({@code reward_tables/<name>}). The editor has no inspector for it, so it is not in the catalog. */
    public static final EditableType REWARD_TABLE = EditableType.of("title icon:item rewards/entries:list hide_preview:bool crate:object crate_drops:object");

    static {
        for (Kind kind : List.of(Kind.QUEST, Kind.LINE, Kind.DECORATION)) {
            DOCUMENTS.put(kind, new ConcurrentSkipListMap<>());
        }
        define(Kind.QUEST, "quest", COMMON + " subtitle description completion_text position size:number"
                + " shape:" + EditableType.choices(QuestShape.values())
                + " requires requirement_mode requirement_state:" + EditableType.choices(Requirement.State.values())
                + " conditions:conditions exclusive_group accept:" + EditableType.choices(AcceptMode.values())
                + " progress_before_unlock:bool objectives_order:" + EditableType.choices(ObjectiveOrder.values())
                + " visibility/~visible:" + EditableType.choices(Visibility.values())
                + " hide_details_until_unlocked:bool reveal_after_objectives:int placeholder:bool optional:bool"
                + " claim:" + EditableType.choices(ClaimMode.values())
                + " aliases tags waypoint objectives:list rewards:list on_complete:list"
                + " repeat max_completions:int time_limit available_from available_until available fail_on:fail_on"
                + " scope:" + EditableType.choices(ProgressScope.values()));
        define(Kind.LINE, "line", COMMON + " order:int description defaults category focus:quest decorations:list theme background");
        define(Kind.DECORATION, "label", "text position color");
        define(Kind.DECORATION, "item", "item:item position");
    }

    private Definitions() {}

    private static void define(Kind kind, String name, String specification) {
        DOCUMENTS.get(kind).put(name, EditableType.of(specification));
    }

    /**
     * Registers a questline decoration type.
     *
     * @throws IllegalStateException when a decoration with that name is already registered
     */
    public static void registerDecoration(String name, EditableType type) {
        if (DOCUMENTS.get(Kind.DECORATION).putIfAbsent(name, type) != null) {
            throw new IllegalStateException("The decoration type '" + name + "' is already registered");
        }
    }

    /** The fields of a type, or null when none is registered. */
    public static @Nullable EditableType type(Kind kind, String name) {
        return switch (kind) {
            case OBJECTIVE -> {
                TypeRegistry.Type<ObjectiveTypes.Parser> type = ObjectiveTypes.get(name);
                yield type == null ? null : type.fields();
            }
            case REWARD -> {
                TypeRegistry.Type<RewardTypes.Parser> type = RewardTypes.get(name);
                yield type == null ? null : type.fields();
            }
            default -> DOCUMENTS.get(kind).get(name);
        };
    }

    /** The fields of every type of a kind, by name. */
    public static SortedMap<String, EditableType> types(Kind kind) {
        return switch (kind) {
            case OBJECTIVE -> ObjectiveTypes.types();
            case REWARD -> RewardTypes.types();
            default -> new TreeMap<>(DOCUMENTS.get(kind));
        };
    }

    /** The quest's fields, which a book's or questline's {@code defaults} share. */
    public static EditableType quest() {
        return DOCUMENTS.get(Kind.QUEST).get("quest");
    }

    /**
     * A document as the parser of its type reads it, see {@link ParseContext#read}.
     *
     * @throws JsonParseException when the type is unknown or a field has the wrong type
     */
    public static JsonObject check(ParseContext context, Kind kind, String name, JsonObject json) {
        EditableType type = type(kind, name);
        if (type == null) {
            throw new JsonParseException(kind == Kind.DECORATION ? "Unknown decoration " + name
                    : "Unknown " + kind.name().toLowerCase(Locale.ROOT) + " type '" + name + "'");
        }
        return context.read(type, json, name);
    }

    /**
     * A raw document with the fields it sets under other names copied to the field names, without warnings; the
     * document itself when its type is unknown. For tools that read documents the way the loader does.
     */
    public static JsonObject canonical(Kind kind, String name, JsonObject json) {
        EditableType type = type(kind, name);
        return type == null ? json : type.canonical(json, (old, field) -> {
        });
    }

    /** Every type's fields as JSON Schema properties, grouped by {@link Kind#name()} and then by type name. */
    public static JsonObject catalog() {
        JsonObject result = new JsonObject();
        for (Kind kind : Kind.values()) {
            JsonObject group = new JsonObject();
            types(kind).forEach((name, type) -> group.add(name, type.properties()));
            result.add(kind.name(), group);
        }
        return result;
    }

    public static JsonObject schema() {
        return schema(catalog());
    }

    /** JSON Schema of a quest file for a catalog, for example one extended by {@link ArcCatalog#addTo}. */
    public static JsonObject schema(JsonObject catalog) {
        JsonObject root = JsonParser.parseString("""
                {"$schema":"https://json-schema.org/draft/2020-12/schema","type":"object","$defs":{}}
                """).getAsJsonObject();
        JsonObject props = catalog.getAsJsonObject(Kind.QUEST.name()).getAsJsonObject("quest");
        root.add("properties", props);
        for (Kind kind : List.of(Kind.OBJECTIVE, Kind.REWARD, Kind.DECORATION)) {
            JsonArray alternatives = new JsonArray();
            catalog.getAsJsonObject(kind.name()).entrySet().forEach(entry -> {
                JsonObject fields = entry.getValue().getAsJsonObject();
                JsonObject constraint = new JsonObject();
                constraint.addProperty("const", entry.getKey());
                fields.add("type", constraint);
                JsonObject variant = JsonParser.parseString("{\"type\":\"object\",\"required\":[\"type\"]}").getAsJsonObject();
                variant.add("properties", fields);
                alternatives.add(variant);
            });
            JsonObject union = new JsonObject();
            union.add("oneOf", alternatives);
            root.getAsJsonObject("$defs").add(kind.name(), union);
        }
        for (String key : List.of("objectives", "rewards", "on_complete")) {
            JsonObject ref = new JsonObject();
            ref.addProperty("$ref", "#/$defs/" + (key.equals("objectives") ? Kind.OBJECTIVE : Kind.REWARD).name());
            props.getAsJsonObject(key).add("items", ref);
        }
        return root;
    }

    public static Path export(Path directory, boolean docs) throws IOException {
        return export(directory, docs, catalog());
    }

    /** Writes the JSON Schema or Markdown reference for a catalog. */
    public static Path export(Path directory, boolean docs, JsonObject catalog) throws IOException {
        Files.createDirectories(directory);
        if (!docs) return Files.writeString(directory.resolve("quest.schema.json"),
                new GsonBuilder().setPrettyPrinting().create().toJson(schema(catalog)));
        StringBuilder out = new StringBuilder("# Questlines\n");
        catalog.entrySet().forEach(group -> {
            out.append("\n## ").append(group.getKey()).append("\n");
            group.getValue().getAsJsonObject().entrySet().forEach(type -> out.append("\n### ").append(type.getKey())
                    .append("\n\n```json\n").append(new GsonBuilder().setPrettyPrinting().create().toJson(type.getValue())).append("\n```\n"));
        });
        return Files.writeString(directory.resolve("questlines.md"), out);
    }
}
