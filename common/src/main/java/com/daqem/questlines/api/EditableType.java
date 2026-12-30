package com.daqem.questlines.api;

import com.daqem.questlines.book.BookEnums;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.DataResult;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiConsumer;

/**
 * The fields of one document type (a quest, questline, objective, reward or decoration type), in inspector order.
 * The editor's inspector, {@code /questlines export schema|docs} and the editor's type catalog are made from them,
 * and every document is checked against them before its type's parser reads it. The editor always keeps the whole
 * document, including keys that are not fields.
 *
 * <p>Build one with {@link #of(String)}; register it with its parser through {@link QuestlinesApi}.
 */
public record EditableType(List<Field> fields) {

    /** A type with no fields of its own. */
    public static final EditableType EMPTY = new EditableType(List.of());

    /** Fields whose schema carries a {@code description} lang key ({@code questlines.editor.field.<name>.description}). */
    private static final Set<String> DESCRIBED = Set.of("components", "predicates", "only_from_crafting",
            "reveal_after_objectives", "placeholder");

    public EditableType {
        fields = List.copyOf(fields);
    }

    /**
     * One field.
     *
     * @param name              the key documents use
     * @param schema            JSON Schema fragment, with optional {@code x-picker}, {@code x-arc}, {@code x-nested} and
     *                          {@code description} (a lang key) annotations
     * @param aliases           other keys a document may use instead; the parser reads them as {@code name}
     * @param deprecatedAliases older keys that are still read as {@code name}, with a warning
     */
    public record Field(String name, JsonObject schema, List<String> aliases, List<String> deprecatedAliases) {
        public Field {
            schema = schema.deepCopy();
            aliases = List.copyOf(aliases);
            deprecatedAliases = List.copyOf(deprecatedAliases);
        }

        public Field(String name, JsonObject schema) {
            this(name, schema, List.of(), List.of());
        }

        /** The schema as the catalog and the exported JSON Schema show it, aliases included. */
        public JsonObject describe() {
            JsonObject described = schema.deepCopy();
            if (!aliases.isEmpty()) {
                described.add("x-aliases", strings(aliases));
            }
            if (!deprecatedAliases.isEmpty()) {
                described.add("x-deprecated-aliases", strings(deprecatedAliases));
            }
            return described;
        }
    }

    /**
     * Builds a type from a list of fields separated by spaces. Each field is a name, optionally followed by other
     * names (a {@code ~} marks a deprecated one) and a hint: {@code loot_table/table},
     * {@code visibility/~visible:always|never}, {@code count:positive}. Hints:
     * <ul>
     *     <li>{@code int}, {@code positive} (an int of at least 1), {@code number}, {@code bool}, {@code list},
     *     {@code object};</li>
     *     <li>{@code conditions} (a list of Arc conditions), {@code arc_reward} (one Arc reward), {@code rewards} (a list
     *     of rewards) and {@code fail_on}, which the inspector edits in a nested editor;</li>
     *     <li>choices separated by {@code |}, see {@link #choices};</li>
     *     <li>anything else names an inspector picker, such as {@code item}, {@code fluid} or {@code quest}.</li>
     * </ul>
     */
    public static EditableType of(String specification) {
        List<Field> fields = new ArrayList<>();
        for (String token : specification.trim().split(" +")) {
            if (token.isEmpty()) {
                continue;
            }
            String[] parts = token.split(":", 2);
            String[] names = parts[0].split("/");
            List<String> aliases = new ArrayList<>();
            List<String> deprecated = new ArrayList<>();
            for (int i = 1; i < names.length; i++) {
                if (names[i].startsWith("~")) {
                    deprecated.add(names[i].substring(1));
                } else {
                    aliases.add(names[i]);
                }
            }
            JsonObject schema = parts.length > 1 ? schema(parts[1]) : new JsonObject();
            if (DESCRIBED.contains(names[0])) {
                schema.addProperty("description", "questlines.editor.field." + names[0] + ".description");
            }
            fields.add(new Field(names[0], schema, aliases, deprecated));
        }
        return new EditableType(fields);
    }

    /** The choice hint for an enum's constants, as book files write them: {@code player|team|server}. */
    public static String choices(Enum<?>[] values) {
        return String.join("|", BookEnums.names(values));
    }

    private static JsonObject schema(String hint) {
        JsonObject schema = new JsonObject();
        switch (hint) {
            case "positive" -> {
                schema.addProperty("minimum", 1);
                schema.addProperty("type", "integer");
            }
            case "int" -> schema.addProperty("type", "integer");
            case "number" -> schema.addProperty("type", "number");
            case "bool" -> schema.addProperty("type", "boolean");
            case "list" -> schema.addProperty("type", "array");
            case "object" -> schema.addProperty("type", "object");
            // Nested editors in the inspector: Arc condition lists, reward lists, fail triggers, an Arc reward.
            case "conditions" -> {
                schema.addProperty("type", "array");
                schema.addProperty("x-arc", "condition");
            }
            case "rewards" -> {
                schema.addProperty("type", "array");
                schema.addProperty("x-nested", "rewards");
            }
            case "fail_on" -> schema.addProperty("x-nested", "fail_on");
            case "arc_reward" -> {
                schema.addProperty("type", "object");
                schema.addProperty("x-arc", "reward");
            }
            default -> {
                if (hint.contains("|")) {
                    schema.add("enum", strings(List.of(hint.split("\\|"))));
                } else {
                    schema.addProperty("x-picker", hint);
                }
            }
        }
        return schema;
    }

    /** This type's fields, then the fields of {@code shared} this type does not declare itself. */
    public EditableType with(EditableType shared) {
        Set<String> names = new HashSet<>();
        fields.forEach(field -> names.add(field.name()));
        List<Field> merged = new ArrayList<>(fields);
        shared.fields.stream().filter(field -> !names.contains(field.name())).forEach(merged::add);
        return new EditableType(merged);
    }

    /**
     * The document with every field a document sets under another name copied to the field's own name, so a parser
     * only reads field names. The field's own name wins when both are set. {@code deprecated} is told about each
     * deprecated name that was used, as {@code (old name, field name)}. Returns {@code json} itself when no other
     * name is used, otherwise a copy.
     */
    public JsonObject canonical(JsonObject json, BiConsumer<String, String> deprecated) {
        JsonObject result = json;
        for (Field field : fields) {
            if (json.has(field.name())) {
                continue;
            }
            String used = first(json, field.aliases());
            if (used == null) {
                used = first(json, field.deprecatedAliases());
                if (used != null) {
                    deprecated.accept(used, field.name());
                }
            }
            if (used != null) {
                if (result == json) {
                    result = json.deepCopy();
                }
                result.add(field.name(), json.get(used).deepCopy());
            }
        }
        return result;
    }

    /** Checks the value of every typed field the document sets: integers, minimums, numbers, booleans, lists and objects. */
    public DataResult<JsonObject> validate(JsonObject json) {
        for (Field field : fields) {
            JsonElement value = json.get(field.name());
            JsonObject schema = field.schema();
            if (value == null || !schema.has("type")) {
                continue;
            }
            JsonPrimitive p = value.isJsonPrimitive() ? value.getAsJsonPrimitive() : null;
            boolean valid = switch (schema.get("type").getAsString()) {
                case "integer" -> p != null && p.isNumber() && p.getAsDouble() == p.getAsInt()
                        && (!schema.has("minimum") || p.getAsInt() >= schema.get("minimum").getAsInt());
                case "number" -> p != null && p.isNumber() && Double.isFinite(p.getAsDouble());
                case "array" -> value.isJsonArray();
                case "object" -> value.isJsonObject();
                case "boolean" -> p != null && p.isBoolean();
                default -> true;
            };
            if (!valid) {
                return DataResult.error(() -> "Invalid '" + field.name() + "', expected " + schema);
            }
        }
        return DataResult.success(json);
    }

    /** The fields as catalog properties, aliases included. */
    public JsonObject properties() {
        JsonObject properties = new JsonObject();
        fields.forEach(field -> properties.add(field.name(), field.describe()));
        return properties;
    }

    private static @Nullable String first(JsonObject json, List<String> names) {
        for (String name : names) {
            if (json.has(name)) {
                return name;
            }
        }
        return null;
    }

    private static JsonArray strings(List<String> values) {
        JsonArray array = new JsonArray();
        values.forEach(array::add);
        return array;
    }
}
