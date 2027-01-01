package com.daqem.questlines.client.gui.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * The editor's state as JSON for in-game tests: questline, selection, other editors and their selections, quests held
 * by others, conflicts, templates, problems and every draft document id with quest titles.
 */
final class EditorStateReport {

    private EditorStateReport() {
    }

    static String describe(EditorScreen screen) {
        JsonObject state = new JsonObject();
        state.addProperty("questline", screen.navigation.questline() == null ? "" : screen.navigation.questline().toString());
        JsonArray selected = new JsonArray();
        screen.navigation.selection().forEach(id -> selected.add(id.toString()));
        state.add("selection", selected);
        screen.others.describe(state);
        JsonArray conflictIds = new JsonArray();
        screen.conflicts().forEach(c -> conflictIds.add(c.get("id").getAsString()));
        state.add("conflicts", conflictIds);
        JsonArray templateNames = new JsonArray();
        if (screen.templates() != null) {
            screen.templates().forEach(t -> templateNames.add(t.get("name").getAsString()));
        }
        state.add("templates", templateNames);
        state.addProperty("problems", screen.problems.size());
        state.addProperty("undo", screen.history.last());
        documents(screen.history.files, state);
        return state.toString();
    }

    /** Every draft document id, and {@code id=title} for documents with a plain title. */
    private static void documents(JsonObject files, JsonObject state) {
        JsonArray ids = new JsonArray();
        JsonArray titles = new JsonArray();
        files.keySet().stream().sorted().forEach(key -> {
            ids.add(key);
            JsonElement doc = files.get(key);
            if (doc.isJsonObject() && doc.getAsJsonObject().has("title") && doc.getAsJsonObject().get("title").isJsonPrimitive()) {
                titles.add(key + "=" + doc.getAsJsonObject().get("title").getAsString());
            }
        });
        state.add("ids", ids);
        state.add("titles", titles);
    }
}
