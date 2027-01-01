package com.daqem.questlines.client.gui.editor;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DraftHistoryTest {

    private long now;
    private final List<JsonObject> sent = new ArrayList<>();

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    private DraftHistory history() {
        return new DraftHistory(json("{\"a\":{\"v\":1}}"), sent::add, () -> now);
    }

    @Test
    void undoRedoRestoresDocumentsAndSendsEveryChange() {
        DraftHistory history = history();
        assertTrue(history.edit("set", json("{\"a\":{\"v\":2},\"b\":{\"v\":3}}")));
        assertEquals(json("{\"a\":{\"v\":2},\"b\":{\"v\":3}}"), history.files);
        assertEquals("set", history.travel(false));
        assertEquals(json("{\"a\":{\"v\":1}}"), history.files);
        assertTrue(sent.getLast().get("b").isJsonNull(), "undo deletes the created document on the server too");
        assertEquals("set", history.travel(true));
        assertEquals(json("{\"a\":{\"v\":2},\"b\":{\"v\":3}}"), history.files);
        assertNull(history.travel(true));
        assertEquals(3, sent.size());
    }

    @Test
    void noOpEditsAreIgnored() {
        DraftHistory history = history();
        assertFalse(history.edit("same", json("{\"a\":{\"v\":1}}")));
        assertFalse(history.edit("missing", json("{\"z\":null}")));
        assertFalse(history.canUndo());
        assertTrue(sent.isEmpty());
    }

    @Test
    void deleteAndUndo() {
        DraftHistory history = history();
        assertTrue(history.edit("delete", json("{\"a\":null}")));
        assertFalse(history.files.has("a"));
        history.travel(false);
        assertEquals(json("{\"v\":1}"), history.files.get("a"));
    }

    @Test
    void typingMergesWithinWindow() {
        DraftHistory history = history();
        history.edit("type", "a.v", json("{\"a\":{\"v\":2}}"));
        now += 500;
        history.edit("type", "a.v", json("{\"a\":{\"v\":3}}"));
        now += DraftHistory.MERGE_WINDOW_MS + 1;
        history.edit("type", "a.v", json("{\"a\":{\"v\":4}}"));
        assertEquals(List.of("type", "type"), history.labels());
        history.travel(false);
        assertEquals(json("{\"v\":3}"), history.files.get("a"));
        history.travel(false);
        assertEquals(json("{\"v\":1}"), history.files.get("a"), "the merged step restores the value before typing started");
        assertFalse(history.canUndo());
    }

    @Test
    void newEditClearsRedo() {
        DraftHistory history = history();
        history.edit("one", json("{\"a\":{\"v\":2}}"));
        history.travel(false);
        assertTrue(history.canRedo());
        history.edit("two", json("{\"a\":{\"v\":5}}"));
        assertFalse(history.canRedo());
    }
}
