package com.daqem.questlines.editor;

import com.daqem.questlines.client.gui.editor.DraftHistory;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

class FindReplaceTest {

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    private static JsonObject files() {
        return json("""
                {"pack:start/_questline": {"title": "Start", "focus": "wood"},
                 "pack:start/wood": {"title": "Gather Wood", "description": ["Chop wood", "Get {item:minecraft:oak_log}"],
                   "icon": "minecraft:oak_log",
                   "objectives": [{"type": "have_item", "id": "oak_log", "item": "oak_log", "count": 4, "title": "Wood"}],
                   "rewards": [{"type": "item", "item": {"id": "minecraft:oak_log", "count": 2}}]},
                 "pack:start/planks": {"title": "Planks from wood", "requires": "wood",
                   "objectives": [{"type": "quest", "quest": "pack:start/wood"}], "subtitle": "after [[wood]]",
                   "rewards": [{"type": "command", "command": "say wood"}]},
                 "pack:other/far": {"requires": ["start/wood#0", {"quest": "start/wood", "state": "started"}]}}
                """);
    }

    @Test
    void textReplacesOnlyPlayerFacingStrings() {
        FindReplace.Result result = FindReplace.run(files(), FindReplace.Mode.TEXT, "wood", "Timber", false);
        assertNull(result.error());
        List<String> paths = result.matches().stream().map(m -> m.document().getPath() + ":" + m.path()).toList();
        assertEquals(List.of("start/planks:title", "start/wood:title", "start/wood:description[0]", "start/wood:objectives[0].title"), paths);
        JsonObject wood = result.changes().getAsJsonObject("pack:start/wood");
        assertEquals("Gather Timber", wood.get("title").getAsString());
        assertEquals("oak_log", wood.getAsJsonArray("objectives").get(0).getAsJsonObject().get("item").getAsString(),
                "ids are not text");
        assertEquals("say wood", result.changes().getAsJsonObject("pack:start/planks").getAsJsonArray("rewards")
                .get(0).getAsJsonObject().get("command").getAsString());
        assertFalse(result.changes().has("pack:start/_questline"), "the focus is an id, not text");
        assertFalse(result.changes().getAsJsonObject("pack:start/planks").get("subtitle").getAsString().contains("Timber"),
                "link targets are ids");
        assertEquals("[[wood|Timber]] and Timber", FindReplace.replaceText("[[wood|wood]] and wood",
                Pattern.compile("wood"), "Timber"));
        assertTrue(FindReplace.run(files(), FindReplace.Mode.TEXT, "wood", "x", true).matches().size() < result.matches().size(),
                "match case skips 'Wood'");
    }

    @Test
    void itemReplacesIdsInAnyFormAndTextTokens() {
        FindReplace.Result result = FindReplace.run(files(), FindReplace.Mode.ITEM, "minecraft:oak_log", "birch_log", false);
        JsonObject wood = result.changes().getAsJsonObject("pack:start/wood");
        assertEquals("minecraft:birch_log", wood.get("icon").getAsString());
        JsonObject objective = wood.getAsJsonArray("objectives").get(0).getAsJsonObject();
        assertEquals("minecraft:birch_log", objective.get("item").getAsString());
        assertEquals("oak_log", objective.get("id").getAsString(), "objective ids are not items");
        assertEquals("minecraft:birch_log", wood.getAsJsonArray("rewards").get(0).getAsJsonObject()
                .getAsJsonObject("item").get("id").getAsString());
        assertEquals("Get {item:minecraft:birch_log}", wood.getAsJsonArray("description").get(1).getAsString());
        assertEquals(4, result.matches().size());
        assertNotNull(FindReplace.run(files(), FindReplace.Mode.ITEM, "Not An Id", "x", false).error());
    }

    @Test
    void questRenameMovesTheDocumentAddsAnAliasAndUpdatesReferences() {
        FindReplace.Result result = FindReplace.run(files(), FindReplace.Mode.QUEST, "pack:start/wood", "logs", false);
        assertNull(result.error());
        JsonObject changes = result.changes();
        assertTrue(changes.get("pack:start/wood").isJsonNull());
        JsonObject moved = changes.getAsJsonObject("pack:start/logs");
        assertEquals(JsonParser.parseString("[\"pack:start/wood\"]"), moved.get("aliases"));
        assertEquals("Gather Wood", moved.get("title").getAsString());
        assertEquals("logs", changes.getAsJsonObject("pack:start/_questline").get("focus").getAsString());
        JsonObject planks = changes.getAsJsonObject("pack:start/planks");
        assertEquals("logs", planks.get("requires").getAsString());
        assertEquals("logs", planks.getAsJsonArray("objectives").get(0).getAsJsonObject().get("quest").getAsString());
        assertEquals("after [[logs]]", planks.get("subtitle").getAsString());
        JsonObject far = changes.getAsJsonObject("pack:other/far");
        assertEquals(JsonParser.parseString("[\"start/logs#0\",{\"quest\":\"start/logs\",\"state\":\"started\"}]"), far.get("requires"));
        assertEquals("questlines.editor.find.taken",
                FindReplace.run(files(), FindReplace.Mode.QUEST, "pack:start/wood", "planks", false).error());
        assertEquals("questlines.editor.find.unknown_quest",
                FindReplace.run(files(), FindReplace.Mode.QUEST, "pack:start/nope", "x", false).error());
    }

    @Test
    void replaceAllIsOneUndoStep() {
        List<JsonObject> sent = new ArrayList<>();
        DraftHistory history = new DraftHistory(files(), sent::add);
        FindReplace.Result result = FindReplace.run(history.files, FindReplace.Mode.QUEST, "pack:start/wood", "logs", false);
        assertTrue(history.edit("replace", result.changes()));
        assertTrue(history.files.has("pack:start/logs"));
        history.travel(false);
        assertEquals(files(), history.files);
        assertFalse(history.canUndo());
    }
}
