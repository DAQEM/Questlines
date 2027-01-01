package com.daqem.questlines.editor;

import com.daqem.questlines.book.files.BookFilesException;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TemplatesTest {

    private static final Identifier T1 = Identifier.parse("pack:machines/t1");
    private static final Identifier T2 = Identifier.parse("pack:machines/t2");
    private static final Identifier OTHER = Identifier.parse("pack:start/intro");

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    private static JsonObject files() {
        return json("""
                {"pack:machines/t1": {"title": "T1", "position": [4, 2], "requires": "start/intro", "aliases": ["pack:old"]},
                 "pack:machines/t2": {"title": "T2", "position": [6, 3], "requires": ["t1", "t1#0"],
                   "description": "After [[t1]] and [[start/intro|the intro]]",
                   "objectives": [{"type": "quest", "quest": "t1"}],
                   "rewards": [{"type": "quest_unlock", "quest": "pack:machines/t1"}]},
                 "pack:start/intro": {"title": "Intro"},
                 "pack:target/existing": {"title": "Taken name", "position": [0, 0]},
                 "pack:target/t1": {"title": "Also taken"}}
                """);
    }

    @Test
    void createUsesLocalNamesRelativePositionsAndFullExternalIds() {
        JsonObject template = Templates.create(files(), List.of(T1, T2), "Machines", "Two tiers");
        assertEquals("Machines", template.get("title").getAsString());
        JsonObject quests = template.getAsJsonObject("quests");
        assertEquals(List.of("t1", "t2"), List.copyOf(quests.keySet()));
        JsonObject t1 = quests.getAsJsonObject("t1");
        assertEquals(JsonParser.parseString("[0,0]"), t1.get("position"));
        assertEquals("pack:start/intro", t1.get("requires").getAsString(), "references outside the template become full ids");
        assertFalse(t1.has("aliases"));
        JsonObject t2 = quests.getAsJsonObject("t2");
        assertEquals(JsonParser.parseString("[2,1]"), t2.get("position"));
        assertEquals(JsonParser.parseString("[\"t1\",\"t1#0\"]"), t2.get("requires"));
        assertEquals("After [[t1]] and [[pack:start/intro|the intro]]", t2.get("description").getAsString());
        assertEquals("t1", t2.getAsJsonArray("objectives").get(0).getAsJsonObject().get("quest").getAsString());
        assertEquals("t1", t2.getAsJsonArray("rewards").get(0).getAsJsonObject().get("quest").getAsString());
    }

    @Test
    void insertGivesFreshIdsAndPointsInternalReferencesAtTheCopies() {
        JsonObject files = files();
        JsonObject template = Templates.create(files, List.of(T1, T2), "Machines", "");
        JsonObject changes = Templates.insert(template, files, Identifier.parse("pack:target"), 10, 5);
        assertEquals(List.of("pack:target/t1_2", "pack:target/t2"), List.copyOf(changes.keySet()),
                "a taken name gets a numbered id");
        JsonObject t1 = changes.getAsJsonObject("pack:target/t1_2");
        assertEquals(JsonParser.parseString("[10,5]"), t1.get("position"));
        assertEquals("pack:start/intro", t1.get("requires").getAsString());
        JsonObject t2 = changes.getAsJsonObject("pack:target/t2");
        assertEquals(JsonParser.parseString("[12,6]"), t2.get("position"));
        assertEquals(JsonParser.parseString("[\"t1_2\",\"t1_2#0\"]"), t2.get("requires"));
        assertEquals("After [[t1_2]] and [[pack:start/intro|the intro]]", t2.get("description").getAsString());
        assertEquals("t1_2", t2.getAsJsonArray("objectives").get(0).getAsJsonObject().get("quest").getAsString());
        // Inserting twice never reuses ids.
        files.asMap().putAll(changes.asMap());
        JsonObject again = Templates.insert(template, files, Identifier.parse("pack:target"), 0, 0);
        assertEquals(List.of("pack:target/t1_3", "pack:target/t2_2"), List.copyOf(again.keySet()));
        assertEquals(JsonParser.parseString("[\"t1_3\",\"t1_3#0\"]"), again.getAsJsonObject("pack:target/t2_2").get("requires"));
    }

    @Test
    void storageRoundTripsYaml(@TempDir Path dir) throws Exception {
        JsonObject template = Templates.create(files(), List.of(T1, T2), "Machines", "Two tiers");
        Path file = Templates.save(dir, "machines", template);
        assertTrue(Files.readString(file).contains("quests:"));
        List<JsonObject> list = Templates.list(dir);
        assertEquals(1, list.size());
        assertEquals("machines", list.getFirst().get("name").getAsString());
        assertEquals(Templates.quests(template).keySet(), Templates.quests(list.getFirst()).keySet());
        BookFilesException invalid = assertThrows(BookFilesException.class, () -> Templates.save(dir, "../evil", template));
        assertEquals(List.of("../evil"), invalid.args());
        assertTrue(Templates.delete(dir, "machines"));
        assertTrue(Templates.list(dir).isEmpty());
        assertEquals("tiered_machine_5", Templates.nameOf("Tiered machine ×5"));
        assertEquals("template", Templates.nameOf("  "));
    }

    @Test
    void questRefsReportsAndDetectsReferences() {
        JsonObject doc = files().getAsJsonObject(T2.toString());
        assertTrue(QuestRefs.references(T2, doc, T1));
        assertTrue(QuestRefs.references(T2, doc, OTHER));
        assertFalse(QuestRefs.references(T2, doc, Identifier.parse("pack:nowhere")));
        List<String> paths = new ArrayList<>();
        QuestRefs.rewrite(T2, T2, doc, id -> id.equals(T1) ? Identifier.parse("pack:machines/basic") : id,
                (path, before, after) -> paths.add(path + "=" + after));
        assertEquals(List.of("requires[0]=basic", "requires[1]=basic#0", "objectives[0].quest=basic",
                "rewards[0].quest=basic", "description=After [[basic]] and [[start/intro|the intro]]"), paths);
    }
}
