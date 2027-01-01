package com.daqem.questlines.book.parse;

import com.daqem.questlines.book.BookProblem;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.Requirement;
import com.daqem.questlines.book.RequirementMode;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Requirement syntax, modes and states, and the requirements {@link BookValidator} reports and drops. */
class RequirementValidationTest extends BookParseTestBase {

    @Test
    void unknownRequirementIsReportedAndDropped() {
        file("line/a", "{\"requires\": [\"missing\", \"b\"]}");
        file("line/b", "{}");
        QuestBook book = parse();
        List<BookProblem> errors = errors(book);
        assertEquals(1, errors.size());
        assertTrue(errors.getFirst().message().contains("pack:line/missing"), errors.getFirst().message());
        assertEquals(List.of(Requirement.quest(id("line/b"))), book.quest(id("line/a")).requires());
    }

    @Test
    void selfRequirementIsReportedAndDropped() {
        file("line/a", "{\"requires\": \"a\"}");
        QuestBook book = parse();
        assertEquals(1, errors(book).size());
        assertTrue(book.quest(id("line/a")).requires().isEmpty());
    }

    @Test
    void parsesAtLeastModesAndStartedRequirements() {
        file("line/a", "{}");
        file("line/b", "{}");
        file("line/c", "{}");
        file("line/d", "{\"requires\": [\"a\", \"b\", \"c\"], \"requirement_mode\": {\"at_least\": 2}}");
        file("line/e", "{\"requires\": [\"a\", \"b\"], \"requirement_mode\": \"at_least:2\", \"requirement_state\": \"started\"}");
        file("line/f", "{\"requires\": [{\"quest\": \"a\", \"state\": \"started\"}, \"b\"], \"requirement_mode\": \"at_least\", \"requirement_count\": 1}");
        QuestBook book = parse();
        assertTrue(errors(book).isEmpty(), () -> "unexpected errors: " + book.problems());
        assertEquals(RequirementMode.atLeast(2), book.quest(id("line/d")).requirementMode());
        assertEquals(RequirementMode.atLeast(2), book.quest(id("line/e")).requirementMode());
        assertEquals(List.of(
                Requirement.quest(id("line/a"), Requirement.State.STARTED),
                Requirement.quest(id("line/b"), Requirement.State.STARTED)
        ), book.quest(id("line/e")).requires());
        assertEquals(List.of(
                Requirement.quest(id("line/a"), Requirement.State.STARTED),
                Requirement.quest(id("line/b"), Requirement.State.COMPLETED)
        ), book.quest(id("line/f")).requires());
    }

    @Test
    void parsesQuestlineAndObjectiveRequirementsAndValidatesThem() {
        file("intro/a", "{\"objectives\": [{\"type\": \"test:dummy\", \"id\": \"first\"}]}");
        file("next/b", "{\"requires\": [\"@intro\", {\"questline\": \"pack:intro\", \"state\": \"started\"}, \"intro/a#first\", {\"quest\": \"intro/a\", \"objective\": \"first\", \"state\": \"started\"}]}");
        file("next/bad_line", "{\"requires\": \"@missing_line\"}");
        file("next/bad_obj", "{\"requires\": \"intro/a#nope\"}");
        QuestBook book = parse();
        Quest b = book.quest(id("next/b"));
        assertEquals(List.of(
                Requirement.questline(id("intro"), Requirement.State.COMPLETED),
                Requirement.questline(id("intro"), Requirement.State.STARTED),
                Requirement.objective(id("intro/a"), "first", Requirement.State.COMPLETED),
                Requirement.objective(id("intro/a"), "first", Requirement.State.STARTED)
        ), b.requires());
        assertEquals(List.of(id("next/b")), book.questlineDependentsOf(id("intro")));
        assertEquals(2, errors(book).size(), () -> book.problems().toString());
        assertTrue(book.quest(id("next/bad_line")).requires().isEmpty());
        assertTrue(book.quest(id("next/bad_obj")).requires().isEmpty());
    }
}
