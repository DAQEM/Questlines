package com.daqem.questlines.importer.ftb;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Lenient readers for SNBT trees: booleans may be {@code true} or {@code 1b}, numbers may be any width. */
final class Nbt {

    private Nbt() {
    }

    static String str(JsonObject nbt, String key) {
        JsonElement value = nbt.get(key);
        return value != null && value.isJsonPrimitive() ? value.getAsString() : "";
    }

    static boolean bool(JsonObject nbt, String key) {
        Boolean value = tristate(nbt, key);
        return value != null && value;
    }

    /** {@code null} when the key is missing, as FTB's {@code Tristate.DEFAULT}. */
    static @Nullable Boolean tristate(JsonObject nbt, String key) {
        JsonElement value = nbt.get(key);
        if (value == null || !value.isJsonPrimitive()) {
            return null;
        }
        JsonPrimitive primitive = value.getAsJsonPrimitive();
        if (primitive.isBoolean()) {
            return primitive.getAsBoolean();
        }
        if (primitive.isNumber()) {
            return primitive.getAsDouble() != 0;
        }
        String text = primitive.getAsString().toLowerCase(Locale.ROOT);
        return text.equals("true") ? Boolean.TRUE : text.equals("false") ? Boolean.FALSE : null;
    }

    static double dbl(JsonObject nbt, String key, double fallback) {
        JsonElement value = nbt.get(key);
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            return fallback;
        }
        return value.getAsDouble();
    }

    static long lng(JsonObject nbt, String key, long fallback) {
        JsonElement value = nbt.get(key);
        if (value == null || !value.isJsonPrimitive()) {
            return fallback;
        }
        if (value.getAsJsonPrimitive().isNumber()) {
            return value.getAsNumber().longValue();
        }
        try {
            return Long.parseLong(value.getAsString());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    static int integer(JsonObject nbt, String key, int fallback) {
        long value = lng(nbt, key, fallback);
        return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, value));
    }

    static JsonObject compound(JsonObject nbt, String key) {
        JsonElement value = nbt.get(key);
        return value != null && value.isJsonObject() ? value.getAsJsonObject() : new JsonObject();
    }

    static List<JsonObject> compounds(JsonObject nbt, String key) {
        List<JsonObject> result = new ArrayList<>();
        JsonElement value = nbt.get(key);
        if (value != null && value.isJsonArray()) {
            for (JsonElement element : value.getAsJsonArray()) {
                if (element.isJsonObject()) {
                    result.add(element.getAsJsonObject());
                }
            }
        }
        return result;
    }

    static List<String> strings(JsonObject nbt, String key) {
        List<String> result = new ArrayList<>();
        JsonElement value = nbt.get(key);
        if (value instanceof JsonArray array) {
            for (JsonElement element : array) {
                if (element.isJsonPrimitive()) {
                    result.add(element.getAsString());
                }
            }
        } else if (value != null && value.isJsonPrimitive()) {
            result.add(value.getAsString());
        }
        return result;
    }

    /**
     * An FTB object id in its canonical form, 16 uppercase hex digits. Accepts hex strings (with an optional
     * {@code #}) and numbers; returns {@code null} for anything else, including 0.
     */
    static @Nullable String hex(@Nullable JsonElement value) {
        if (value == null || !value.isJsonPrimitive()) {
            return null;
        }
        long id;
        if (value.getAsJsonPrimitive().isNumber()) {
            id = value.getAsLong();
        } else {
            String text = value.getAsString().trim();
            if (text.startsWith("#")) {
                text = text.substring(1);
            }
            if (text.isEmpty() || text.length() > 16) {
                return null;
            }
            try {
                id = Long.parseUnsignedLong(text, 16);
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return id == 0 ? null : String.format(Locale.ROOT, "%016X", id);
    }

    static @Nullable String hex(String text) {
        return hex(new JsonPrimitive(text));
    }
}
