package com.daqem.questlines.editor;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class LangExportTest {

    @TempDir Path temp;

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    @Test
    void exportsEveryTextUnderItsDerivedKey() throws Exception {
        Map<Identifier, JsonObject> documents = new LinkedHashMap<>();
        documents.put(Identifier.parse("pack:book"), json("{\"title\": \"My Pack\", \"categories\": [{\"id\": \"basics\"}]}"));
        documents.put(Identifier.parse("pack:start/_questline"), json("{\"description\": [\"Welcome\", \"to **the** pack\"]}"));
        documents.put(Identifier.parse("pack:start/first_tree"), json("""
                {"title": "First *Tree*", "description": "Punch a tree.\\nThen another.",
                 "objectives": [{"type": "checkmark", "title": "Done?"}, {"type": "checkmark", "id": "named", "title": "Named"},
                                {"type": "checkmark", "title": {"text": "component"}}]}
                """));
        documents.put(Identifier.parse("pack:reward_tables/loot"), json("{}"));
        Map<String, String> entries = LangExport.entries(documents, Map.of("custom.key", "Kept", "quest.pack.start.first_tree.title", "Old"));

        assertEquals("My Pack", entries.get("book.pack.book.title"));
        assertEquals("Basics", entries.get("category.pack.basics.title"));
        assertEquals("Start", entries.get("questline.pack.start.title"));
        assertEquals("Welcome\nto **the** pack", entries.get("questline.pack.start.description"), "descriptions keep their Markdown");
        assertEquals("First Tree", entries.get("quest.pack.start.first_tree.title"));
        assertEquals("Punch a tree.\nThen another.", entries.get("quest.pack.start.first_tree.description"));
        assertEquals("Done?", entries.get("quest.pack.start.first_tree.objective.0.title"));
        assertEquals("Named", entries.get("quest.pack.start.first_tree.objective.named.title"));
        assertFalse(entries.containsKey("quest.pack.start.first_tree.objective.2.title"));
        assertEquals("Loot", entries.get("reward_table.pack.loot.title"));
        assertEquals("Kept", entries.get("custom.key"));

        Path file = LangExport.export(temp, documents, Map.of());
        assertEquals(temp.resolve("lang/en_us.json"), file);
        assertEquals("First Tree", json(Files.readString(file)).get("quest.pack.start.first_tree.title").getAsString());
    }

    @Test
    void exportsRewardTitlesAndMarkdownDescriptions() {
        Map<Identifier, JsonObject> documents = new LinkedHashMap<>();
        documents.put(Identifier.parse("pack:start/a"), json("""
                {"description": "**Bold** start\n---\nPage two", "completion_text": ["Well *done*"],
                 "rewards": [{"type": "xp", "amount": 5, "title": "Some *XP*"},
                             {"type": "item", "item": "minecraft:stone"},
                             {"type": "choice", "title": "Pick", "options": [{"type": "xp", "amount": 1, "title": "Small"}]},
                             {"type": "questlines:random", "rewards": [{"weight": 2, "reward": {"type": "xp", "amount": 1, "title": "Lucky"}}]}]}
                """));
        documents.put(Identifier.parse("pack:reward_tables/loot"), json("""
                {"title": "Loot", "rewards": [{"type": "xp", "amount": 1, "title": "Table entry"}, {"type": "xp", "amount": 2}]}
                """));
        Map<String, String> entries = LangExport.entries(documents, Map.of());

        assertEquals("**Bold** start\n---\nPage two", entries.get("quest.pack.start.a.description"));
        assertEquals("Well *done*", entries.get("quest.pack.start.a.completion_text"));
        assertEquals("Some XP", entries.get("quest.pack.start.a.reward.0.title"));
        assertFalse(entries.containsKey("quest.pack.start.a.reward.1.title"));
        assertEquals("Pick", entries.get("quest.pack.start.a.reward.2.title"));
        assertEquals("Small", entries.get("quest.pack.start.a.reward.2.option.0.title"));
        assertEquals("Lucky", entries.get("quest.pack.start.a.reward.3.entry.0.title"));
        assertEquals("Table entry", entries.get("reward_table.pack.loot.entry.0.title"));
        assertFalse(entries.containsKey("reward_table.pack.loot.entry.1.title"));
    }
}
