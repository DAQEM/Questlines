package com.daqem.questlines.client.gui.editor;

import org.junit.jupiter.api.Test;

import java.util.List;

import static com.daqem.questlines.client.gui.book.BookFixtures.id;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class QuestPathTest {

    @Test
    void rootPointsAtTheDocument() {
        QuestPath root = QuestPath.root(id("q"));
        assertEquals(id("q"), root.quest());
        assertEquals(List.of(), root.path());
    }

    @Test
    void childAppendsAStepWithoutChangingTheParent() {
        QuestPath root = QuestPath.root(id("q"));
        QuestPath objective = root.child("objectives").child(2);
        QuestPath item = objective.child("item");

        assertEquals(List.of("objectives", 2), objective.path());
        assertEquals(List.of("objectives", 2, "item"), item.path());
        assertEquals(List.of(), root.path());
        assertEquals(id("q"), item.quest());
        assertThrows(UnsupportedOperationException.class, () -> item.path().add("x"), "paths are immutable");
    }

    @Test
    void pathsWithTheSameStepsAreEqual() {
        assertEquals(QuestPath.root(id("q")).child("rewards").child(0), new QuestPath(id("q"), List.of("rewards", 0)));
        assertNotEquals(QuestPath.root(id("q")).child("rewards"), QuestPath.root(id("other")).child("rewards"));
    }
}
