package com.daqem.questlines.client.gui.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Reads and replaces values deep inside a document, for the nested inspector. A path is a list of object keys
 * ({@link String}) and list indexes ({@link Integer}). Writes return a changed copy and never modify their input.
 */
public final class JsonPath {

    private JsonPath() {
    }

    /** The value at a path, or null when a step is missing or has the wrong shape. */
    public static @Nullable JsonElement get(@Nullable JsonElement root, List<?> path) {
        JsonElement current = root;
        for (Object step : path) {
            if (current == null) {
                return null;
            }
            if (step instanceof Integer index) {
                if (!current.isJsonArray() || index < 0 || index >= current.getAsJsonArray().size()) {
                    return null;
                }
                current = current.getAsJsonArray().get(index);
            } else {
                if (!current.isJsonObject()) {
                    return null;
                }
                current = current.getAsJsonObject().get(String.valueOf(step));
            }
        }
        return current;
    }

    /**
     * A copy of {@code root} with the value at {@code path} replaced; null removes it (an object key, or a list
     * element). Missing objects and lists along the way are created; an index equal to the list size appends.
     */
    public static JsonObject set(JsonObject root, List<?> path, @Nullable JsonElement value) {
        if (path.isEmpty()) {
            return value != null && value.isJsonObject() ? value.getAsJsonObject().deepCopy() : new JsonObject();
        }
        JsonObject copy = root.deepCopy();
        JsonElement parent = copy;
        for (int i = 0; i < path.size() - 1; i++) {
            Object step = path.get(i);
            boolean nextIsIndex = path.get(i + 1) instanceof Integer;
            JsonElement child = get(parent, List.of(step));
            if (child == null || (nextIsIndex ? !child.isJsonArray() : !child.isJsonObject())) {
                child = nextIsIndex ? new JsonArray() : new JsonObject();
                put(parent, step, child);
            }
            parent = child;
        }
        Object last = path.getLast();
        if (value == null) {
            if (last instanceof Integer index && parent.isJsonArray()) {
                if (index >= 0 && index < parent.getAsJsonArray().size()) {
                    parent.getAsJsonArray().remove((int) index);
                }
            } else if (parent.isJsonObject()) {
                parent.getAsJsonObject().remove(String.valueOf(last));
            }
        } else {
            put(parent, last, value.deepCopy());
        }
        return copy;
    }

    private static void put(JsonElement parent, Object step, JsonElement value) {
        if (step instanceof Integer index && parent.isJsonArray()) {
            JsonArray array = parent.getAsJsonArray();
            if (index >= 0 && index < array.size()) {
                array.set(index, value);
            } else {
                array.add(value);
            }
        } else if (parent.isJsonObject()) {
            parent.getAsJsonObject().add(String.valueOf(step), value);
        }
    }

    /** A copy of {@code root} with the list element at {@code path + index} moved by {@code offset} places. */
    public static @Nullable JsonObject move(JsonObject root, List<?> listPath, int index, int offset) {
        JsonElement list = get(root, listPath);
        if (list == null || !list.isJsonArray()) {
            return null;
        }
        JsonArray array = list.getAsJsonArray();
        int target = index + offset;
        if (index < 0 || index >= array.size() || target < 0 || target >= array.size()) {
            return null;
        }
        List<JsonElement> elements = new ArrayList<>(array.deepCopy().asList());
        JsonElement moved = elements.remove(index);
        elements.add(target, moved);
        JsonArray result = new JsonArray();
        elements.forEach(result::add);
        return set(root, listPath, result);
    }

    /** {@code objectives[1].conditions[0]} for a path. */
    public static String describe(List<?> path) {
        StringBuilder out = new StringBuilder();
        for (Object step : path) {
            if (step instanceof Integer index) {
                out.append('[').append(index).append(']');
            } else {
                if (!out.isEmpty()) {
                    out.append('.');
                }
                out.append(step);
            }
        }
        return out.toString();
    }
}
