package com.daqem.questlines.editor;

import com.daqem.arc.api.definition.ArcCodecs;
import com.daqem.arc.api.definition.ArcDefinition;
import com.daqem.arc.api.definition.ArcField;
import com.daqem.questlines.Questlines;
import com.daqem.questlines.book.parse.Definitions;
import com.daqem.questlines.integration.jobsplus.JobsPlusCompat;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.resources.Identifier;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Maps ArcLib's typed field metadata ({@link ArcDefinition}, {@link ArcField}) to the editor catalog's field
 * schemas, so the generated inspector, JSON Schema and docs cover every registered Arc type, including other mods'.
 *
 * <p>Arc rewards join the {@code REWARD} group under their full id ({@code arc:item}), which books already accept
 * directly as quest rewards. Conditions, actions and plain Arc rewards get their own groups ({@code ARC_CONDITION},
 * {@code ARC_ACTION}, {@code ARC_REWARD}) for the nested inspector. ArcLib stays free of UI code; the widget
 * choice happens in the inspector from the schema hints written here.
 */
public final class ArcCatalog {

    /** The catalog groups this class adds; each starts with {@link #GROUP_PREFIX}. */
    public static final String GROUP_PREFIX = "ARC_";
    public static final String CONDITIONS = GROUP_PREFIX + "CONDITION";
    public static final String ACTIONS = GROUP_PREFIX + "ACTION";
    public static final String REWARDS = GROUP_PREFIX + "REWARD";

    /** Arc registries whose entries have a picker in the inspector. */
    private static final Map<String, String> PICKERS = Map.of(
            "minecraft:item", "item",
            "minecraft:block", "block",
            "minecraft:entity_type", "entity",
            "minecraft:mob_effect", "effect");

    private ArcCatalog() {
    }

    /** Adds Arc definitions to a catalog from {@link Definitions#catalog()}. Call on the server after registration. */
    public static JsonObject addTo(JsonObject catalog) {
        List<ArcDefinition<?>> definitions = ArcCodecs.definitions(Questlines.API.getId("editor"));
        JsonObject rewards = catalog.getAsJsonObject(Definitions.Kind.REWARD.name());
        JsonObject conditions = new JsonObject();
        JsonObject actions = new JsonObject();
        JsonObject arcRewards = new JsonObject();
        for (ArcDefinition<?> definition : definitions) {
            if (!definition.supportsEncoding()) {
                continue;
            }
            String id = definition.id().toString();
            JsonObject fields = fields(definition.fields());
            if ("jobsplus".equals(definition.id().getNamespace()) && JobsPlusCompat.isLoaded()) {
                attachSuggestions(fields, "job", JobsPlusCompat.jobIds());
                attachSuggestions(fields, "powerup", JobsPlusCompat.powerupIds());
            }
            switch (definition.kind()) {
                case REWARD -> {
                    // Plain Arc rewards for nested editors (the "reward" of an "arc" reward, an action's rewards).
                    arcRewards.add(id, fields.deepCopy());
                    if (!rewards.has(id)) {
                        // Quest rewards may also carry a title and icon.
                        fields.add("title", new JsonObject());
                        JsonObject icon = new JsonObject();
                        icon.addProperty("x-picker", "item");
                        fields.add("icon", icon);
                        rewards.add(id, fields);
                    }
                }
                case CONDITION -> conditions.add(id, fields);
                case ACTION -> actions.add(id, fields);
                default -> {
                }
            }
        }
        catalog.add(CONDITIONS, conditions);
        catalog.add(ACTIONS, actions);
        catalog.add(REWARDS, arcRewards);
        return catalog;
    }

    static JsonObject fields(List<ArcField> fields) {
        JsonObject result = new JsonObject();
        for (ArcField field : fields) {
            result.add(field.name(), schema(field));
        }
        return result;
    }

    static JsonObject schema(ArcField field) {
        JsonObject schema = new JsonObject();
        switch (field.type()) {
            case BOOLEAN -> schema.addProperty("type", "boolean");
            case INTEGER -> schema.addProperty("type", "integer");
            case NUMBER -> schema.addProperty("type", "number");
            case ENUM -> {
                JsonArray choices = new JsonArray();
                field.choices().forEach(choices::add);
                schema.add("enum", choices);
            }
            case ITEM -> schema.addProperty("x-picker", "item");
            case BLOCK -> schema.addProperty("x-picker", "block");
            case EFFECT -> schema.addProperty("x-picker", "effect");
            case IDENTIFIER -> {
                Identifier registry = field.registry();
                String picker = registry == null ? null : PICKERS.get(registry.toString());
                if (picker != null) {
                    schema.addProperty("x-picker", picker);
                }
            }
            case OBJECT, CONDITION, REWARD -> schema.addProperty("x-arc", field.type().name().toLowerCase(Locale.ROOT));
            default -> {
            }
        }
        if (field.min() != null) {
            schema.addProperty("minimum", field.min());
        }
        if (field.max() != null) {
            schema.addProperty("maximum", field.max());
        }
        if (field.defaultValue() != null) {
            schema.add("default", field.defaultValue().deepCopy());
        }
        if (field.required()) {
            schema.addProperty("x-required", true);
        }
        if (field.tags()) {
            schema.addProperty("x-tags", true);
        }
        if (!field.children().isEmpty()) {
            schema.add("properties", fields(field.children()));
        }
        schema.addProperty("description", field.descriptionKey());
        if (field.list()) {
            JsonObject list = new JsonObject();
            list.addProperty("type", "array");
            list.add("items", schema);
            list.addProperty("description", field.descriptionKey());
            return list;
        }
        return schema;
    }

    /** Attaches {@code x-suggestions} metadata to a field schema when non-empty suggestions exist. */
    static void attachSuggestions(JsonObject fields, String fieldName, List<String> suggestions) {
        if (suggestions.isEmpty() || !fields.has(fieldName) || !fields.get(fieldName).isJsonObject()) {
            return;
        }
        JsonArray array = new JsonArray();
        suggestions.forEach(array::add);
        fields.getAsJsonObject(fieldName).add("x-suggestions", array);
    }
}
