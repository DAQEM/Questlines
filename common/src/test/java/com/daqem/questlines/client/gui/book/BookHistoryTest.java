package com.daqem.questlines.client.gui.book;

import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import static com.daqem.questlines.client.gui.book.BookFixtures.id;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BookHistoryTest {

    @Test
    void emptyHistoryCannotMove() {
        BookHistory history = new BookHistory();
        assertFalse(history.canGoBack());
        assertFalse(history.canGoForward());
        assertNull(history.back());
        assertNull(history.forward());
    }

    @Test
    void walksBackAndForwardLikeABrowser() {
        BookHistory history = new BookHistory();
        history.record(id("a"));
        assertFalse(history.canGoBack(), "a single entry has nothing behind it");
        history.record(id("b"));
        history.record(id("c"));

        assertTrue(history.canGoBack());
        assertFalse(history.canGoForward());
        assertEquals(id("b"), history.back());
        assertEquals(id("a"), history.back());
        assertFalse(history.canGoBack());
        assertNull(history.back(), "stays at the oldest entry");

        assertTrue(history.canGoForward());
        assertEquals(id("b"), history.forward());
        assertEquals(id("c"), history.forward());
        assertNull(history.forward(), "stays at the newest entry");
    }

    @Test
    void recordingTheCurrentQuestAgainAddsNothing() {
        BookHistory history = new BookHistory();
        history.record(id("a"));
        history.record(id("b"));
        history.record(id("b"));
        assertEquals(id("a"), history.back());
        assertFalse(history.canGoBack());
    }

    @Test
    void recordingAfterGoingBackDropsTheEntriesAhead() {
        BookHistory history = new BookHistory();
        history.record(id("a"));
        history.record(id("b"));
        history.record(id("c"));
        history.back();
        history.back();
        history.record(id("d"));

        assertFalse(history.canGoForward(), "b and c are gone");
        assertEquals(id("a"), history.back());
        assertEquals(id("d"), history.forward());
        assertNull(history.forward());
    }

    @Test
    void keepsOnlyTheNewest32Entries() {
        BookHistory history = new BookHistory();
        for (int i = 0; i < 40; i++) {
            history.record(id("q" + i));
        }
        Identifier oldest = null;
        int steps = 0;
        for (Identifier back = history.back(); back != null; back = history.back()) {
            oldest = back;
            steps++;
        }
        assertEquals(31, steps);
        assertEquals(id("q8"), oldest);
    }
}
