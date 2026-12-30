package com.daqem.questlines.client.gui.editor;

import com.google.gson.JsonObject;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The type catalog the server sends with the draft: for each group ({@code QUEST}, {@code OBJECTIVE},
 * {@code REWARD}, {@code ARC_CONDITION}, ...) the types it has and the JSON schema fragment of each type's fields.
 */
record TypeCatalog(JsonObject json) {

    /** The type names of a group, empty when the server sent none. */
    List<String> types(String group) {
        JsonObject types = json.getAsJsonObject(group);
        return types == null ? List.of() : new ArrayList<>(types.keySet());
    }

    /** The field schemas of a type, empty when the group or type is unknown. */
    JsonObject spec(@Nullable String group, String type) {
        JsonObject types = group == null ? null : json.getAsJsonObject(group);
        return types != null && types.has(type) ? types.getAsJsonObject(type) : new JsonObject();
    }
}
