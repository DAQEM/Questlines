package com.daqem.questlines.book.parse;

import com.daqem.questlines.book.BookProblem;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.Requirement;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Requirement cycles are reported and broken predictably; see {@link RequirementCycles}. */
class RequirementCyclesTest extends BookParseTestBase {

    @Test
    void cyclesAreReportedAndBroken() {
        file("line/a", "{\"requires\": \"c\"}");
        file("line/b", "{\"requires\": \"a\"}");
        file("line/c", "{\"requires\": \"b\"}");
        file("line/d", "{\"requires\": \"c\"}");
        QuestBook book = parse();
        List<BookProblem> errors = errors(book);
        assertEquals(1, errors.size(), () -> "expected one cycle report, got " + book.problems());
        assertTrue(errors.getFirst().message().startsWith("Requirement cycle"), errors.getFirst().message());
        // The requirement held by the alphabetically last quest in the cycle (c, which requires b) is dropped.
        assertTrue(book.quest(id("line/c")).requires().isEmpty(), () -> "c's requirement should be dropped: " + book.quest(id("line/c")).requires());
        assertEquals(List.of(Requirement.quest(id("line/c"))), book.quest(id("line/a")).requires());
        assertEquals(List.of(Requirement.quest(id("line/a"))), book.quest(id("line/b")).requires());
        assertEquals(id("line/c"), errors.getFirst().source());
        assertEquals(List.of(Requirement.quest(id("line/c"))), book.quest(id("line/d")).requires());
    }

    @Test
    void cycleBreakingDoesNotDependOnFileOrder() {
        file("line/z", "{\"requires\": \"m\"}");
        file("line/m", "{\"requires\": \"z\"}");
        QuestBook book = parse();
        assertEquals(1, errors(book).size());
        assertTrue(book.quest(id("line/z")).requires().isEmpty(), "z is alphabetically last, so its requirement is dropped");
        assertEquals(List.of(Requirement.quest(id("line/z"))), book.quest(id("line/m")).requires());
    }

    @Test
    void twoSeparateCyclesAreBothBroken() {
        file("line/a", "{\"requires\": \"b\"}");
        file("line/b", "{\"requires\": \"a\"}");
        file("line/x", "{\"requires\": \"y\"}");
        file("line/y", "{\"requires\": \"x\"}");
        QuestBook book = parse();
        assertEquals(2, errors(book).size(), () -> String.valueOf(book.problems()));
        assertTrue(book.quest(id("line/b")).requires().isEmpty());
        assertTrue(book.quest(id("line/y")).requires().isEmpty());
    }

    @Test
    void diamondDependencyIsNotACycle() {
        file("line/a", "{}");
        file("line/b", "{\"requires\": \"a\"}");
        file("line/c", "{\"requires\": \"a\"}");
        file("line/d", "{\"requires\": [\"b\", \"c\"]}");
        assertTrue(errors(parse()).isEmpty());
    }

    @Test
    void breaksCyclesThroughQuestlineRequirements() {
        file("alpha/a", "{\"requires\": \"@beta\"}");
        file("beta/b", "{\"requires\": \"alpha/a\"}");
        QuestBook book = parse();
        List<BookProblem> errors = errors(book);
        assertEquals(1, errors.size(), () -> book.problems().toString());
        assertEquals(id("beta/b"), errors.getFirst().source());
        assertTrue(book.quest(id("beta/b")).requires().isEmpty());
        assertEquals(List.of(Requirement.questline(id("beta"), Requirement.State.COMPLETED)), book.quest(id("alpha/a")).requires());
    }
}
