package com.daqem.questlines.editor;

import com.daqem.questlines.book.BookLint;
import com.daqem.questlines.book.BookProblem;
import com.daqem.questlines.book.BookTranslations;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.files.BookFiles;
import com.daqem.questlines.book.parse.BookParser;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Parses book documents the way a reload would and reports their problems, located in the files they come from: for
 * the editor's problems panel, for publishing, and for {@code /questlines validate}.
 */
final class DraftValidation {

    private DraftValidation() {
    }

    /** Parses {@code documents} as a whole book, keeping the read errors of the loaded files. */
    static QuestBook validate(HolderLookup.Provider registries, BookFiles live, Map<Identifier, JsonObject> documents) {
        BookParser parser = parser(registries, live, documents);
        parser.problems().addAll(live.errors);
        return parser.parse(documents);
    }

    /** Parses {@code documents} as a whole book; read errors of the loaded files are left out. */
    static QuestBook parse(HolderLookup.Provider registries, BookFiles live, Map<Identifier, JsonObject> documents) {
        return parser(registries, live, documents).parse(documents);
    }

    private static BookParser parser(HolderLookup.Provider registries, BookFiles live, Map<Identifier, JsonObject> documents) {
        return new BookParser(registries.createSerializationContext(JsonOps.INSTANCE))
                .locator(problem -> live.locate(problem, documents))
                .translations(BookTranslations.current()::has);
    }

    /** Problems of a draft for the editor panel: load problems, then the extra checks of {@link BookLint}. */
    static JsonArray problems(QuestBook book, BookFiles live, Map<Identifier, JsonObject> documents) {
        List<BookProblem> all = new ArrayList<>(book.problems());
        BookLint.lint(book, documents, BookTranslations::known, BookTranslations.current()).forEach(problem -> all.add(live.locate(problem, documents)));
        return toJson(all);
    }

    static JsonArray toJson(List<BookProblem> list) {
        JsonArray problems = new JsonArray();
        for (BookProblem problem : list) {
            JsonObject entry = new JsonObject();
            entry.addProperty("id", problem.source().toString());
            entry.addProperty("error", problem.error());
            entry.addProperty("message", problem.message());
            if (problem.document() != null) {
                entry.addProperty("document", problem.document().toString());
            }
            if (problem.file() != null) {
                entry.addProperty("file", problem.file());
            }
            if (problem.line() > 0) {
                entry.addProperty("line", problem.line());
            }
            if (problem.field() != null) {
                entry.addProperty("field", problem.field());
            }
            problems.add(entry);
        }
        return problems;
    }
}
