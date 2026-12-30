package com.daqem.questlines.client.gui.editor;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InspectorViewTest {

    private final InspectorView view = new InspectorView();

    @Test
    void startsOnTheQuestTabWithNothingOpen() {
        assertEquals("quest", view.tab);
        assertEquals("", view.filter);
        assertEquals(-1, view.entry);
        assertEquals(-1, view.frameEntry);
        assertNull(view.takeScrollTarget());
        assertFalse(view.highlighted("title"));
    }

    @Test
    void focusingAListFieldOpensItsTabAndEntry() {
        view.filter = "search";
        view.frameEntry = 3;
        view.frameJson = true;

        view.focus("objectives[1].item");

        assertEquals("objectives", view.tab);
        assertEquals(1, view.entry);
        assertEquals("", view.filter, "the search is cleared so the field shows");
        assertEquals(-1, view.frameEntry);
        assertFalse(view.frameJson);
        assertTrue(view.frames.isEmpty());
        assertTrue(view.highlighted("item"));
        assertFalse(view.highlighted("count"));
        assertFalse(view.highlighted(null));
    }

    @Test
    void focusingAListEntryWithoutAFieldHighlightsNothing() {
        view.focus("rewards[12]");
        assertEquals("rewards", view.tab);
        assertEquals(12, view.entry);
        assertNull(view.takeScrollTarget());
    }

    @Test
    void focusingAQuestFieldHighlightsItsTopLevelKey() {
        view.tab = "rewards";
        view.focus("fail_on[0].action");
        assertEquals("quest", view.tab);
        assertTrue(view.highlighted("fail_on"));

        view.focus("title");
        assertTrue(view.highlighted("title"));
        assertFalse(view.highlighted("fail_on"), "a new focus replaces the outline");
    }

    @Test
    void theScrollTargetIsTakenOnce() {
        view.focus("objectives[0].count");
        assertEquals("count", view.takeScrollTarget());
        assertNull(view.takeScrollTarget());
        assertTrue(view.highlighted("count"), "the outline stays after scrolling");
    }

    @Test
    void focusingNothingReturnsToTheQuestForm() {
        view.focus("objectives[2].item");
        view.focus(null);
        assertEquals("quest", view.tab);
        assertFalse(view.highlighted("item"));
        assertNull(view.takeScrollTarget());

        view.tab = "rewards";
        view.focus("");
        assertEquals("quest", view.tab);
    }

    @Test
    void closeNestedReturnsToTheTopLevel() {
        view.entry = 4;
        view.frameEntry = 2;
        view.closeNested();
        assertEquals(-1, view.entry);
        assertEquals(-1, view.frameEntry);
        assertTrue(view.frames.isEmpty());
    }
}
