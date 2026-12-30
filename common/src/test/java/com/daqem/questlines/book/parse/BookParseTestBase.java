package com.daqem.questlines.book.parse;

import com.daqem.questlines.book.BookProblem;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.support.TestQuests;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.BeforeAll;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Builds a book from files in the {@code pack} namespace and parses it. Objective and reward types that need the
 * mod's {@code Knot} instance (and a bootstrapped registry) are not available in plain unit tests, so books use
 * {@code test:dummy} objectives and {@code test:reward} rewards or the built-in types that work without it.
 */
abstract class BookParseTestBase {

    @BeforeAll
    static void registerTestTypes() {
        TestQuests.registerTypes();
    }

    private final Map<Identifier, JsonObject> files = new LinkedHashMap<>();

    protected void file(String path, String json) {
        files.put(Identifier.fromNamespaceAndPath("pack", path), JsonParser.parseString(json).getAsJsonObject());
    }

    protected QuestBook parse() {
        return new BookParser(JsonOps.INSTANCE).parse(files);
    }

    protected static List<BookProblem> errors(QuestBook book) {
        return book.problems().stream().filter(BookProblem::error).toList();
    }

    protected static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("pack", path);
    }
}
