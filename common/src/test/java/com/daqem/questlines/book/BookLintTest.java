package com.daqem.questlines.book;

import com.daqem.questlines.book.parse.BookParser;
import com.daqem.questlines.support.TestQuests;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class BookLintTest {

    @BeforeAll
    static void registerTestTypes() {
        TestQuests.registerTypes();
    }

    private final Map<Identifier, JsonObject> files = new LinkedHashMap<>();

    private void file(String path, String json) {
        files.put(Identifier.fromNamespaceAndPath("pack", path), JsonParser.parseString(json).getAsJsonObject());
    }

    private static final String DONE = "\"objectives\": [{\"type\": \"test:dummy\"}], \"rewards\": [{\"type\": \"test:reward\"}]";

    private List<BookProblem> lint(String... knownKeys) {
        QuestBook book = new BookParser(JsonOps.INSTANCE).parse(files);
        return BookLint.lint(book, files, key -> List.of(knownKeys).contains(key));
    }

    private static List<String> about(List<BookProblem> problems, String path) {
        return problems.stream().filter(p -> p.source().getPath().equals(path)).map(BookProblem::message).toList();
    }

    @Test
    void findsQuestsThatCanNeverUnlock() {
        file("line/x", "{" + DONE + ", \"exclusive_group\": \"path\"}");
        file("line/y", "{" + DONE + ", \"exclusive_group\": \"path\"}");
        file("line/both", "{" + DONE + ", \"requires\": [\"x\", \"y\"]}");
        file("line/after", "{" + DONE + ", \"requires\": \"both\"}");
        file("line/either", "{" + DONE + ", \"requires\": [\"x\", \"y\"], \"requirement_mode\": \"any\"}");
        file("line/many", "{" + DONE + ", \"requires\": [\"x\"], \"requirement_mode\": {\"at_least\": 2}}");
        List<BookProblem> problems = lint();

        assertTrue(about(problems, "line/both").getFirst().contains("exclusive group 'path'"), problems::toString);
        assertTrue(about(problems, "line/after").getFirst().contains("pack:line/both"), problems::toString);
        assertTrue(about(problems, "line/either").isEmpty(), problems::toString);
        assertTrue(about(problems, "line/x").isEmpty(), problems::toString);
        assertEquals(1, about(problems, "line/many").size(), problems::toString);
        assertTrue(problems.stream().noneMatch(BookProblem::error));
    }

    @Test
    void warnsAboutMissingRewardsUnknownIdsAndTranslations() {
        file("line/a", """
                {"objectives": [{"type": "test:dummy", "conditions": [{"type": "arc:items", "items": ["minecraft:stone", "minecraft:no_such_item"]}]}],
                 "title": {"translate": "pack.unknown.key"}, "subtitle": {"translate": "pack.known.key"}}
                """);
        file("line/_questline", "{\"decorations\": [{\"type\": \"item\", \"item\": \"minecraft:not_an_item\", \"position\": [0, 0]}]}");
        List<BookProblem> problems = lint("pack.known.key");

        assertEquals(List.of("Quest has no rewards", "Unknown item 'minecraft:no_such_item' (not in the current pack)",
                "Missing translation for 'pack.unknown.key'"), about(problems, "line/a"), problems::toString);
        BookProblem item = problems.stream().filter(p -> p.message().contains("no_such_item")).findFirst().orElseThrow();
        assertEquals("objectives[0].conditions[0].items[1]", item.field());
        BookProblem decoration = problems.stream().filter(p -> p.message().contains("not_an_item")).findFirst().orElseThrow();
        assertEquals(Identifier.fromNamespaceAndPath("pack", "line"), decoration.source());
        assertEquals(Identifier.fromNamespaceAndPath("pack", "line/_questline"), decoration.document());
    }

    @Test
    void checksIdsAndTagsAgainstTheRegistry() {
        assertNull(BookLint.checkId(BuiltInRegistries.ITEM, "minecraft:stone"));
        assertNull(BookLint.checkId(BuiltInRegistries.ENTITY_TYPE, "zombie"));
        assertNotNull(BookLint.checkId(BuiltInRegistries.BLOCK, "minecraft:diamond"));
        assertNotNull(BookLint.checkId(BuiltInRegistries.ITEM, "#minecraft:no_such_tag"));
    }
}
