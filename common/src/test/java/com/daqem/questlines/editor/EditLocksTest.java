package com.daqem.questlines.editor;

import com.daqem.questlines.client.gui.editor.DraftHistory;
import com.daqem.questlines.client.gui.editor.JsonPath;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class EditLocksTest {

    private static final UUID ALICE = new UUID(0, 1);
    private static final UUID BOB = new UUID(0, 2);
    private static final Identifier Q = Identifier.parse("pack:q");
    private static final Identifier R = Identifier.parse("pack:r");

    @Test
    void firstSelectorHoldsTheLockUntilItDeselects() {
        EditLocks locks = new EditLocks();
        locks.select(ALICE, List.of(Q));
        locks.select(BOB, List.of(Q, R));
        assertEquals(ALICE, locks.owner(Q));
        assertEquals(BOB, locks.owner(R));
        assertEquals(Set.of(Q), locks.heldByOthers(BOB, List.of(Q, R)));
        locks.select(ALICE, List.of());
        assertEquals(BOB, locks.owner(Q), "the lock passes to the other editor that still selects it");
        locks.remove(BOB);
        assertNull(locks.owner(Q));
        assertTrue(locks.heldByOthers(ALICE, List.of(Q, R)).isEmpty());
    }

    @Test
    void takeOverMovesTheLock() {
        EditLocks locks = new EditLocks();
        locks.select(ALICE, List.of(Q));
        locks.takeOver(BOB, List.of(Q));
        assertEquals(BOB, locks.owner(Q));
        assertEquals(Set.of(Q), locks.heldByOthers(ALICE, List.of(Q)));
        locks.select(BOB, List.of());
        assertEquals(ALICE, locks.owner(Q), "Alice still has it selected");
    }

    @Test
    void remoteChangesDropUndoStepsOfTheSameDocument() {
        DraftHistory history = new DraftHistory(json("{\"a\":{\"v\":1},\"b\":{\"v\":1}}"), ignored -> {
        });
        history.edit("a", json("{\"a\":{\"v\":2}}"));
        history.edit("b", json("{\"b\":{\"v\":2}}"));
        assertEquals(Set.of(), history.applyRemote(json("{\"b\":{\"v\":2}}")), "an equal remote document changes nothing");
        assertEquals(Set.of("b"), history.applyRemote(json("{\"b\":{\"v\":9}}")));
        assertEquals(List.of("a"), history.labels(), "the step on b would overwrite the remote change");
        assertEquals(Set.of("a"), history.applyRemote(json("{\"a\":null}")));
        assertFalse(history.canUndo());
        assertFalse(history.files.has("a"));
    }

    @Test
    void jsonPathReadsAndWritesNestedValues() {
        JsonObject doc = json("{\"objectives\":[{\"conditions\":[{\"type\":\"arc:and\",\"conditions\":[]}]}]}");
        List<Object> path = List.of("objectives", 0, "conditions", 0, "conditions");
        assertEquals(JsonParser.parseString("[]"), JsonPath.get(doc, path));
        JsonObject added = JsonPath.set(doc, List.of("objectives", 0, "conditions", 0, "conditions", 0),
                json("{\"type\":\"arc:is_sneaking\",\"inverted\":true}"));
        assertEquals(true, JsonPath.get(added, List.of("objectives", 0, "conditions", 0, "conditions", 0, "inverted")).getAsBoolean());
        assertEquals(JsonParser.parseString("[]"), JsonPath.get(doc, path), "writes copy");
        JsonObject created = JsonPath.set(new JsonObject(), List.of("fail_on", 0, "action"), JsonParser.parseString("\"arc:on_death\""));
        assertEquals(json("{\"fail_on\":[{\"action\":\"arc:on_death\"}]}"), created);
        JsonObject removed = JsonPath.set(added, List.of("objectives", 0, "conditions", 0), null);
        assertEquals(JsonParser.parseString("[]"), JsonPath.get(removed, List.of("objectives", 0, "conditions")));
        JsonObject list = json("{\"l\":[1,2,3]}");
        assertEquals(json("{\"l\":[2,1,3]}"), JsonPath.move(list, List.of("l"), 0, 1));
        assertNull(JsonPath.move(list, List.of("l"), 2, 1));
        assertEquals("objectives[0].conditions[0].conditions", JsonPath.describe(path));
        assertNull(JsonPath.get(doc, List.of("objectives", 5)));
    }

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }
}
