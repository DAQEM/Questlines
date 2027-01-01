package com.daqem.questlines.client.gui.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** Converts between a field's JSON value and the text of its edit box, checking the schema's type and bounds. */
final class FieldText {

    private FieldText() {
    }

    /** The text shown for a value: strings as they are, anything else as JSON. */
    static String text(@Nullable JsonElement value) {
        if (value == null || value.isJsonNull()) {
            return "";
        }
        if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
            return value.getAsString();
        }
        return value.toString();
    }

    /** Typed input; an empty box resets the field. Strings that look like JSON are read as JSON. */
    static @Nullable JsonElement parse(String input, @Nullable String type, List<Component> errors, JsonObject schema) {
        String trimmed = input.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        try {
            if ("integer".equals(type) || "number".equals(type)) {
                return number(trimmed, type, errors, schema);
            }
            if ("array".equals(type) || trimmed.startsWith("{") || trimmed.startsWith("[")) {
                return json(trimmed, type);
            }
        } catch (RuntimeException e) {
            errors.add(Component.translatable("questlines.editor.error.format", type == null ? "json" : type));
            return null;
        }
        if (trimmed.equals("true") || trimmed.equals("false")) {
            return new JsonPrimitive(Boolean.parseBoolean(trimmed));
        }
        return new JsonPrimitive(input);
    }

    /** A number within the schema's {@code minimum} and {@code maximum}; throws when it is not a number. */
    private static @Nullable JsonElement number(String trimmed, String type, List<Component> errors, JsonObject schema) {
        double number = Double.parseDouble(trimmed);
        if (!Double.isFinite(number) || ("integer".equals(type) && number != Math.rint(number))) {
            throw new NumberFormatException();
        }
        if (schema.has("minimum") && number < schema.get("minimum").getAsDouble()) {
            errors.add(Component.translatable("questlines.editor.error.minimum", schema.get("minimum").getAsString()));
            return null;
        }
        if (schema.has("maximum") && number > schema.get("maximum").getAsDouble()) {
            errors.add(Component.translatable("questlines.editor.error.maximum", schema.get("maximum").getAsString()));
            return null;
        }
        return "integer".equals(type) ? new JsonPrimitive((long) number) : new JsonPrimitive(number);
    }

    /** JSON text; a single value typed into an array field becomes a one-entry array. */
    private static JsonElement json(String trimmed, @Nullable String type) {
        JsonElement parsed = JsonParser.parseString(trimmed);
        if ("array".equals(type) && !parsed.isJsonArray()) {
            JsonArray single = new JsonArray();
            single.add(parsed);
            return single;
        }
        return parsed;
    }
}
