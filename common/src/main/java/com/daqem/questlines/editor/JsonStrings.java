package com.daqem.questlines.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Walks every string value of a JSON tree with its dotted path, such as {@code objectives[0].title}, and writes back
 * the values the visitor changes. Find and replace and quest reference rewriting decide from the keys above a value
 * whether it is text, an item id or neither.
 */
final class JsonStrings {

    /**
     * A string value.
     *
     * @param keys the object keys from the top of the tree down to the value; list positions are not keys
     */
    record Value(String path, String text, List<String> keys) {

        /** The key the value is written under, or the key of the list it is in; empty at the top of the tree. */
        String key() {
            return keys.isEmpty() ? "" : keys.getLast();
        }

        /** Whether any key above the value is one of {@code names}. */
        boolean below(Set<String> names) {
            for (String key : keys) {
                if (names.contains(key)) {
                    return true;
                }
            }
            return false;
        }
    }

    @FunctionalInterface
    interface Visitor {
        /** The new text of a value, or null to leave it as it is. */
        @Nullable String visit(Value value);
    }

    private JsonStrings() {
    }

    /** Visits the string values of {@code element} in document order. */
    static void walk(JsonElement element, Visitor visitor) {
        walk(element, "", new ArrayList<>(), visitor);
    }

    private static void walk(JsonElement element, String path, List<String> keys, Visitor visitor) {
        if (element.isJsonObject()) {
            for (var entry : element.getAsJsonObject().entrySet()) {
                String child = path.isEmpty() ? entry.getKey() : path + "." + entry.getKey();
                keys.add(entry.getKey());
                JsonElement after = visit(entry.getValue(), child, keys, visitor);
                if (after != null) {
                    entry.setValue(after);
                }
                keys.removeLast();
            }
        } else if (element.isJsonArray()) {
            JsonArray array = element.getAsJsonArray();
            for (int i = 0; i < array.size(); i++) {
                JsonElement after = visit(array.get(i), path + "[" + i + "]", keys, visitor);
                if (after != null) {
                    array.set(i, after);
                }
            }
        }
    }

    /** The replacement of a changed string value, or null after walking into anything else. */
    private static @Nullable JsonElement visit(JsonElement value, String path, List<String> keys, Visitor visitor) {
        if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
            String after = visitor.visit(new Value(path, value.getAsString(), List.copyOf(keys)));
            return after == null ? null : new JsonPrimitive(after);
        }
        walk(value, path, keys, visitor);
        return null;
    }
}
