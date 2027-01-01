package com.daqem.questlines.client.gui.book;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static com.daqem.questlines.client.gui.book.BookFixtures.id;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BookSessionTest {

    @AfterEach
    void reset() {
        BookSession.reset();
    }

    @Test
    void categoriesFollowTheirDefaultUntilToggled() {
        assertTrue(BookSession.isCategoryCollapsed(id("cat"), true));
        assertFalse(BookSession.isCategoryCollapsed(id("cat"), false));

        BookSession.toggleCategory(id("cat"), true);
        assertFalse(BookSession.isCategoryCollapsed(id("cat"), true), "toggled open from its collapsed default");
        assertFalse(BookSession.isCategoryCollapsed(id("cat"), false), "the toggled state wins over any default");

        BookSession.toggleCategory(id("cat"), true);
        assertTrue(BookSession.isCategoryCollapsed(id("cat"), false));
        assertFalse(BookSession.isCategoryCollapsed(id("other"), false), "other categories are untouched");
    }

    @Test
    void camerasAreKeptPerQuestline() {
        assertNull(BookSession.camera(id("line")));
        BookSession.saveCamera(id("line"), 12.5, -4, 1.5F);
        BookSession.saveCamera(id("other"), 1, 2, 0.5F);
        assertEquals(new BookSession.Camera(12.5, -4, 1.5F), BookSession.camera(id("line")));
        BookSession.saveCamera(id("line"), 0, 0, 1.0F);
        assertEquals(new BookSession.Camera(0, 0, 1.0F), BookSession.camera(id("line")));
        assertEquals(new BookSession.Camera(1, 2, 0.5F), BookSession.camera(id("other")));
    }

    @Test
    void resetForgetsEverything() {
        BookSession.questline = id("line");
        BookSession.sidebarScroll = 40;
        BookSession.FILTERS.add(QuestFilter.Category.COMPLETED);
        BookSession.listView = true;
        BookSession.home = true;
        BookSession.saveCamera(id("line"), 1, 1, 1);
        BookSession.toggleCategory(id("cat"), false);

        BookSession.reset();

        assertNull(BookSession.questline);
        assertEquals(0, BookSession.sidebarScroll);
        assertTrue(BookSession.FILTERS.isEmpty());
        assertFalse(BookSession.listView);
        assertFalse(BookSession.home);
        assertNull(BookSession.camera(id("line")));
        assertFalse(BookSession.isCategoryCollapsed(id("cat"), false));
    }
}
