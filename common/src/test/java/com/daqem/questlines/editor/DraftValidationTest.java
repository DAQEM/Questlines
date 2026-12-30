package com.daqem.questlines.editor;

import com.daqem.questlines.book.BookProblem;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.files.BookFiles;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class DraftValidationTest {

    private static final RegistryAccess REGISTRIES = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
    private static final Identifier QUEST = Identifier.parse("pack:line/start");

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    private static Map<Identifier, JsonObject> book(String quest) {
        Map<Identifier, JsonObject> documents = new LinkedHashMap<>();
        documents.put(QUEST, json(quest));
        return documents;
    }

    private static BookFiles liveWithReadError() {
        BookFiles live = new BookFiles(Path.of("unused"));
        live.errors.add(new BookProblem(Identifier.parse("pack:broken"), true, "Could not read broken.yaml"));
        return live;
    }

    @Test
    void validateParsesTheDraftAndKeepsReadErrors() {
        QuestBook book = DraftValidation.validate(REGISTRIES, liveWithReadError(), book("{ \"title\": \"Start\" }"));
        assertNotNull(book.quest(QUEST));
        assertEquals("Could not read broken.yaml", book.problems().getFirst().message(), "read errors come first");
        assertTrue(book.problems().stream().anyMatch(problem -> problem.message().startsWith("Quest has no objectives")),
                "and the draft's own problems follow");
    }

    @Test
    void parseLeavesReadErrorsOut() {
        QuestBook book = DraftValidation.parse(REGISTRIES, liveWithReadError(), book("{ \"title\": \"Start\" }"));
        assertNotNull(book.quest(QUEST));
        assertTrue(book.problems().stream().noneMatch(problem -> problem.message().startsWith("Could not read")), book.problems().toString());
        assertTrue(book.problems().stream().noneMatch(BookProblem::error), book.problems().toString());
    }

    @Test
    void problemsOfTheDraftAreReported() {
        Map<Identifier, JsonObject> documents = book("{ \"title\": \"Start\", \"requires\": [\"missing\"] }");
        BookFiles live = new BookFiles(Path.of("unused"));
        QuestBook book = DraftValidation.parse(REGISTRIES, live, documents);
        BookProblem missing = book.problems().stream().filter(problem -> problem.message().contains("missing")).findFirst()
                .orElseThrow(() -> new AssertionError(book.problems().toString()));
        JsonArray problems = DraftValidation.problems(book, live, documents);
        assertTrue(problems.size() >= book.problems().size(), "load problems, then lint");
        JsonObject entry = null;
        for (var element : problems) {
            if (element.getAsJsonObject().get("message").getAsString().equals(missing.message())) {
                entry = element.getAsJsonObject();
            }
        }
        assertNotNull(entry, problems.toString());
        assertEquals("pack:line/start", entry.get("id").getAsString());
        assertEquals(missing.error(), entry.get("error").getAsBoolean());
    }

    @Test
    void toJsonWritesOnlyTheKnownParts() {
        BookProblem located = new BookProblem(QUEST, true, "Bad", QUEST, "objectives[0].count", "pack/line/start.yaml", 12);
        BookProblem plain = new BookProblem(Identifier.parse("pack:book"), false, "Warn", null, null, null, 0);
        JsonArray json = DraftValidation.toJson(List.of(located, plain));
        assertEquals(json("""
                { "id": "pack:line/start", "error": true, "message": "Bad", "document": "pack:line/start",
                  "file": "pack/line/start.yaml", "line": 12, "field": "objectives[0].count" }"""), json.get(0));
        assertEquals(json("{ \"id\": \"pack:book\", \"error\": false, \"message\": \"Warn\" }"), json.get(1));
    }
}
