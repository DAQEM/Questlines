package com.daqem.questlines.book.parse;

import com.daqem.questlines.book.AcceptMode;
import com.daqem.questlines.book.BookProblem;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.Questline;
import com.daqem.questlines.book.Requirement;
import com.daqem.questlines.book.RequirementMode;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Whole books: files sorted into book, questlines and quests, cross-file references and where problems are reported. */
class BookParserTest extends BookParseTestBase {

    @Test
    void resolvesRequirementsAndQuestlines() {
        file("line/_questline", "{\"title\": \"My Line\", \"order\": 3}");
        file("line/a", "{}");
        file("line/b", "{\"requires\": \"a\"}");
        file("other/c", "{\"requires\": [\"line/b\", \"pack:line/a\"], \"requirement_mode\": \"any\"}");
        QuestBook book = parse();

        assertTrue(errors(book).isEmpty(), () -> "unexpected errors " + book.problems());
        assertEquals(3, book.quests().size());
        assertEquals(List.of(Requirement.quest(id("line/a"))), book.quest(id("line/b")).requires());
        Quest c = book.quest(id("other/c"));
        assertEquals(List.of(Requirement.quest(id("line/b")), Requirement.quest(id("line/a"))), c.requires());
        assertEquals(RequirementMode.ANY, c.requirementMode());
        assertEquals(id("other"), c.questline());

        Questline line = book.questline(id("line"));
        assertNotNull(line);
        assertEquals("My Line", line.title().getString());
        assertEquals(3, line.order());
        // "other" has no _questline file and gets an implicit one with a prettified title.
        Questline other = book.questline(id("other"));
        assertNotNull(other);
        assertEquals("Other", other.title().getString());
        assertEquals(List.of(id("line/b"), id("other/c")), book.dependentsOf(id("line/a")));
    }

    @Test
    void questlinesAreSortedByOrder() {
        file("b/_questline", "{\"order\": 2}");
        file("a/_questline", "{\"order\": 5}");
        file("c/_questline", "{\"order\": -1}");
        QuestBook book = parse();
        assertEquals(List.of(id("c"), id("b"), id("a")), book.questlines().stream().map(Questline::id).toList());
    }

    @Test
    void problemsNameTheirField() {
        file("line/a", "{}");
        file("line/bad", "{\"requires\": [\"b\"], \"claim\": \"sometimes\"}");
        file("line/b", "{\"requires\": [\"pack:line/a\", \"gone\"], \"aliases\": [\"old_b\", \"line/a\"]}");
        file("line/_questline", "{\"focus\": \"nope\"}");
        QuestBook book = parse();

        BookProblem claim = errors(book).stream().filter(p -> p.source().equals(id("line/bad"))).findFirst().orElseThrow();
        assertTrue(claim.error());
        assertEquals("claim", claim.field());
        assertEquals(id("line/bad"), claim.document());
        assertTrue(book.problems().stream().anyMatch(p -> p.source().equals(id("line/b"))
                && "requires[1]".equals(p.field()) && p.message().contains("gone")), book.problems()::toString);
        assertTrue(book.problems().stream().anyMatch(p -> "aliases[1]".equals(p.field())), book.problems()::toString);
        BookProblem focus = book.problems().stream().filter(p -> "focus".equals(p.field())).findFirst().orElseThrow();
        assertEquals(id("line/_questline"), focus.document());
        assertEquals(id("line"), focus.source());
    }

    @Test
    void parsesBookCategoriesFocusAliasesTagsAcceptAndOnComplete() {
        file("book", """
                {
                  "title": "Pack Quests",
                  "defaults": { "accept": "manual", "progress_before_unlock": true },
                  "categories": [
                    { "id": "main", "title": "Main Story", "order": 0 }
                  ]
                }
                """);
        file("intro/_questline", """
                { "title": "Intro", "category": "main", "focus": "start" }
                """);
        file("intro/start", """
                {
                  "aliases": ["old_start"],
                  "tags": ["Tutorial", "Core"],
                  "completion_text": "Well done!",
                  "objectives": [{ "type": "test:dummy", "id": "o" }],
                  "on_complete": [{ "type": "test:reward" }]
                }
                """);
        file("intro/next", """
                {
                  "accept": "auto",
                  "requires": "old_start",
                  "objectives": [{ "type": "test:dummy", "id": "o" }]
                }
                """);
        QuestBook book = parse();
        assertTrue(errors(book).isEmpty(), () -> book.problems().toString());
        assertEquals("Pack Quests", book.title().getString());
        assertEquals(1, book.categories().size());
        assertEquals("Main Story", book.category(id("main")).title().getString());
        Questline intro = book.questline(id("intro"));
        assertEquals(id("main"), intro.category());
        assertEquals(id("intro/start"), intro.focus());
        Quest start = book.quest(id("intro/start"));
        assertEquals(AcceptMode.MANUAL, start.accept());
        assertTrue(start.progressBeforeUnlock());
        assertEquals(List.of("tutorial", "core"), start.tags());
        assertEquals(1, start.completionText().size());
        assertEquals(1, start.onComplete().size());
        // Alias resolves both in book.quest(...) and in requires.
        assertEquals(start, book.quest(id("intro/old_start")));
        assertEquals(List.of(Requirement.quest(id("intro/start"))), book.quest(id("intro/next")).requires());
    }
}
