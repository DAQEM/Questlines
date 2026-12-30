package com.daqem.questlines.editor;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class DraftOpsTest {

    private static final Identifier LINE = Identifier.parse("pack:start");
    private static final Identifier A = Identifier.parse("pack:start/a");
    private static final Identifier B = Identifier.parse("pack:start/b");
    private static final Identifier C = Identifier.parse("pack:other/c");

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    private static JsonObject files() {
        return json("""
                {"pack:start/_questline": {"title": "Start"},
                 "pack:start/a": {"title": "A", "position": [0, 0], "custom_key": 7},
                 "pack:start/b": {"title": "B", "position": {"x": 2, "y": 1}, "requires": "a"},
                 "pack:other/c": {"title": "C", "requires": ["start/b", "pack:start/a#0"]},
                 "pack:reward_tables/loot": {"entries": []},
                 "pack:book": {}}
                """);
    }

    @Test
    void listsQuestsAndQuestlines() {
        JsonObject files = files();
        assertEquals(List.of(A, B), DraftOps.questsIn(files, LINE));
        assertEquals(List.of(Identifier.parse("pack:other"), LINE), DraftOps.questlines(files));
        assertFalse(DraftOps.isQuest(Identifier.parse("pack:start/_questline")));
        assertFalse(DraftOps.isQuest(Identifier.parse("pack:reward_tables/loot")));
    }

    @Test
    void moveSnapsToHalfCellsAndKeepsUnknownKeys() {
        JsonObject changes = DraftOps.move(files(), List.of(A, B), 1.3, 0.2, true);
        assertEquals(json("{\"title\":\"A\",\"position\":[1.5,0],\"custom_key\":7}"), changes.get(A.toString()));
        assertEquals(JsonParser.parseString("[3.5,1]"), changes.getAsJsonObject(B.toString()).get("position"));
        JsonObject free = DraftOps.move(files(), List.of(A), 0.25, 0, false);
        assertEquals(JsonParser.parseString("[0.25,0]"), free.getAsJsonObject(A.toString()).get("position"));
    }

    @Test
    void referencesAreShortest() {
        assertEquals("a", DraftOps.reference(B, A));
        assertEquals("start/a", DraftOps.reference(C, A));
        assertEquals("other:x/y", DraftOps.reference(A, Identifier.parse("other:x/y")));
    }

    @Test
    void linkAndUnlink() {
        JsonObject files = files();
        assertTrue(DraftOps.link(files, A, B).isEmpty(), "already linked");
        assertTrue(DraftOps.link(files, A, A).isEmpty(), "self link");
        JsonObject linked = DraftOps.link(files, B, A);
        assertEquals("b", linked.getAsJsonObject(A.toString()).get("requires").getAsString());

        JsonObject unlinked = DraftOps.unlink(files, A, B);
        assertFalse(unlinked.getAsJsonObject(B.toString()).has("requires"));
        // Objective requirements on a quest also count as links to it.
        JsonObject c = DraftOps.unlink(files, A, C).getAsJsonObject(C.toString());
        assertEquals(JsonParser.parseString("[\"start/b\"]"), c.get("requires"));
    }

    @Test
    void deleteRemovesDanglingRequirements() {
        JsonObject changes = DraftOps.delete(files(), List.of(A));
        assertTrue(changes.get(A.toString()).isJsonNull());
        assertFalse(changes.getAsJsonObject(B.toString()).has("requires"));
        assertEquals(JsonParser.parseString("[\"start/b\"]"), changes.getAsJsonObject(C.toString()).get("requires"));
    }

    @Test
    void createPicksFreeIdAndIsValid() {
        JsonObject files = files();
        files.add("pack:start/new_quest", new JsonObject());
        JsonObject changes = DraftOps.create(files, LINE, 3, 4, "New", A);
        String key = changes.keySet().iterator().next();
        assertEquals("pack:start/new_quest_2", key);
        JsonObject doc = changes.getAsJsonObject(key);
        assertEquals("a", doc.get("requires").getAsString());
        assertEquals("checkmark", doc.getAsJsonArray("objectives").get(0).getAsJsonObject().get("type").getAsString());
        assertEquals(Identifier.parse("pack:quest"), DraftOps.freeId(new JsonObject(), Identifier.parse("pack:main"), "Quest!", Set.of()));
    }

    @Test
    void copyRemapsInternalRequirements() {
        JsonObject files = files();
        Map<Identifier, JsonObject> docs = new LinkedHashMap<>();
        docs.put(A, files.getAsJsonObject(A.toString()));
        docs.put(B, files.getAsJsonObject(B.toString()));
        JsonObject changes = DraftOps.copy(docs, files, Identifier.parse("pack:other"), 1, 1);
        assertTrue(changes.has("pack:other/a"));
        JsonObject b = changes.getAsJsonObject("pack:other/b");
        assertEquals(JsonParser.parseString("[\"a\"]"), b.get("requires"));
        assertEquals(JsonParser.parseString("[3,2]"), b.get("position"));

        JsonObject same = DraftOps.copy(Map.of(B, files.getAsJsonObject(B.toString())), files, LINE, 0, 0);
        assertEquals(JsonParser.parseString("[\"a\"]"), same.getAsJsonObject("pack:start/b_2").get("requires"),
                "requirements outside the copied set keep pointing at the original");
    }

    @Test
    void moveToQuestlineRewritesRequirementsOnTheMovedQuestsInPlace() {
        JsonObject files = files();
        Identifier third = Identifier.parse("pack:third");
        DraftOps.Moved moved = DraftOps.moveToQuestline(files, Map.of(B, files.getAsJsonObject(B.toString())), third);
        Identifier fresh = Identifier.parse("pack:third/b");
        assertEquals(List.of(fresh), moved.fresh());
        JsonObject changes = moved.changes();
        assertTrue(changes.get(B.toString()).isJsonNull(), "the quest leaves its old questline");
        assertEquals(JsonParser.parseString("[\"start/a\"]"), changes.getAsJsonObject(fresh.toString()).get("requires"),
                "the copy still requires the quest that stayed behind");
        assertEquals(JsonParser.parseString("[\"third/b\", \"pack:start/a#0\"]"), changes.getAsJsonObject(C.toString()).get("requires"),
                "a dependent in another questline follows the move and keeps its order and its other requirements");
        assertFalse(changes.has(A.toString()), "quests that neither moved nor depend on a moved quest are untouched");
    }

    @Test
    void moveToQuestlineKeepsObjectiveAndStateRequirements() {
        JsonObject files = json("""
                {"pack:start/a": {"title": "A"},
                 "pack:start/b": {"title": "B", "requires": "a#kill"},
                 "pack:start/e": {"title": "E", "requires": ["a#kill", "b"]},
                 "pack:other/d": {"title": "D", "requires": {"quest": "pack:start/a", "state": "started"}}}
                """);
        Map<Identifier, JsonObject> docs = new LinkedHashMap<>();
        docs.put(A, files.getAsJsonObject(A.toString()));
        docs.put(B, files.getAsJsonObject(B.toString()));
        JsonObject changes = DraftOps.moveToQuestline(files, docs, Identifier.parse("pack:third")).changes();
        assertEquals(JsonParser.parseString("[\"a#kill\"]"), changes.getAsJsonObject("pack:third/b").get("requires"),
                "a requirement between moved quests keeps its objective");
        assertEquals(JsonParser.parseString("[\"third/a#kill\", \"third/b\"]"), changes.getAsJsonObject("pack:start/e").get("requires"));
        assertEquals(json("{\"quest\": \"third/a\", \"state\": \"started\"}"), changes.getAsJsonObject("pack:other/d").get("requires"),
                "an object requirement keeps its state and its single-value form");
    }

    @Test
    void copyKeepsTheObjectivePartOfRequirementsBetweenCopies() {
        JsonObject files = json("""
                {"pack:start/a": {"title": "A"},
                 "pack:start/b": {"title": "B", "requires": ["a#kill", {"quest": "a", "state": "started"}]}}
                """);
        Map<Identifier, JsonObject> docs = new LinkedHashMap<>();
        docs.put(A, files.getAsJsonObject(A.toString()));
        docs.put(B, files.getAsJsonObject(B.toString()));
        JsonObject changes = DraftOps.copy(docs, files, LINE, 0, 0);
        assertEquals(JsonParser.parseString("[\"a_2#kill\", {\"quest\": \"a_2\", \"state\": \"started\"}]"),
                changes.getAsJsonObject("pack:start/b_2").get("requires"));
    }

    @Test
    void clipboardRoundTrip() {
        String text = DraftOps.clipboard(files(), List.of(A, B));
        Map<Identifier, JsonObject> parsed = DraftOps.parseClipboard(text);
        assertEquals(List.of(A, B), List.copyOf(parsed.keySet()));
        assertEquals(7, parsed.get(A).get("custom_key").getAsInt());
        assertTrue(DraftOps.parseClipboard("{\"title\":\"x\"}").isEmpty());
        assertTrue(DraftOps.parseClipboard("not json {").isEmpty());
    }

    @Test
    void listEntries() {
        JsonObject files = json("{\"pack:start/a\":{\"objectives\":[{\"type\":\"x\"},{\"type\":\"y\"}]}}");
        JsonObject moved = DraftOps.moveListEntry(files, A, "objectives", 0, 1);
        assertEquals(JsonParser.parseString("[{\"type\":\"y\"},{\"type\":\"x\"}]"), moved.getAsJsonObject(A.toString()).get("objectives"));
        assertTrue(DraftOps.moveListEntry(files, A, "objectives", 1, 1).isEmpty());
        JsonObject added = DraftOps.setListEntry(files, A, "rewards", -1, json("{\"type\":\"xp\"}"));
        assertEquals(1, added.getAsJsonObject(A.toString()).getAsJsonArray("rewards").size());
        JsonObject removed = DraftOps.setListEntry(json("{\"pack:start/a\":{\"rewards\":[{}]}}"), A, "rewards", 0, null);
        assertFalse(removed.getAsJsonObject(A.toString()).has("rewards"));
    }

    @Test
    void dependents() {
        assertEquals(List.of(B), DraftOps.dependents(files()).get(A).stream().filter(B::equals).toList());
    }

    @Test
    void clipboardIsYamlAndAcceptsJson() {
        JsonObject files = json("{\"pack:a/b\":{\"title\":\"B\",\"position\":[1,1]}}");
        String text = DraftOps.clipboard(files, List.of(Identifier.parse("pack:a/b")));
        assertFalse(text.trim().startsWith("{"), text);
        assertEquals(1, DraftOps.parseClipboard(text).size());
        assertEquals(1, DraftOps.parseClipboard("{\"questlines:clipboard\":{\"pack:a/b\":{}}}").size());
    }

    @Test
    void positionsThatDoNotParseShowAtTheOrigin() {
        assertArrayEquals(new float[]{1.5F, -2}, DraftOps.position(json("{\"position\": [1.5, -2]}")));
        assertArrayEquals(new float[]{3, 0}, DraftOps.position(json("{\"position\": {\"x\": 3}}")));
        assertArrayEquals(new float[]{4, 5}, DraftOps.position(json("{\"position\": [\"4\", 5]}")), "numbers in strings parse");
        for (String invalid : List.of("[1]", "[\"a\", 1]", "[[1], 2]", "{\"x\": true}", "{\"x\": {}}", "7")) {
            assertArrayEquals(new float[]{0, 0}, DraftOps.position(json("{\"position\": " + invalid + "}")), invalid);
        }
    }

    @Test
    void requiredQuestsSkipEntriesThatDoNotParse() {
        JsonObject doc = json("{\"requires\": [\"b\", \"Bad Id!\", \"@other\", {\"quest\": \"c\", \"state\": \"nope\"}, [1], \"\"]}");
        assertEquals(List.of(B), DraftOps.requiredQuests(A, doc));
    }
}
