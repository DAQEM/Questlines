package com.daqem.questlines.editor;

import com.daqem.questlines.client.gui.editor.TextDiff;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class DraftRebaseTest {

    private static final Identifier A = Identifier.parse("pack:a");
    private static final Identifier B = Identifier.parse("pack:b");
    private static final Identifier C = Identifier.parse("pack:c");
    private static final Identifier D = Identifier.parse("pack:d");
    private static final Identifier E = Identifier.parse("pack:e");

    private static JsonObject doc(String title) {
        return JsonParser.parseString("{\"title\":\"" + title + "\"}").getAsJsonObject();
    }

    @Test
    void untouchedDocumentsFollowTheFilesAndBothSidedChangesConflict() {
        Map<Identifier, JsonObject> base = Map.of(A, doc("a"), B, doc("b"), C, doc("c"), D, doc("d"));
        // A: only the file changed. B: only the draft changed. C: both, differently. D: both, the same way.
        // E: created on disk. D also exists in the draft.
        Map<Identifier, JsonObject> fresh = Map.of(A, doc("a2"), B, doc("b"), C, doc("c-file"), D, doc("d2"), E, doc("e"));
        Map<Identifier, JsonObject> draft = new HashMap<>(Map.of(A, doc("a"), B, doc("b-mine"), C, doc("c-mine"), D, doc("d2")));
        DraftRebase.Result result = DraftRebase.rebase(base, fresh, draft, Map.of());
        assertEquals(doc("a2"), result.changes().get(A.toString()));
        assertEquals(doc("e"), result.changes().get(E.toString()));
        assertFalse(result.changes().has(B.toString()));
        assertFalse(result.changes().has(D.toString()));
        assertEquals(List.of(C), result.conflicts().stream().map(DraftRebase.Conflict::id).toList());
        DraftRebase.Conflict conflict = result.conflicts().getFirst();
        assertEquals(doc("c-mine"), conflict.mine());
        assertEquals(doc("c-file"), conflict.file());
        assertEquals(doc("c"), conflict.base());
        assertEquals(doc("c-file"), DraftRebase.resolve(conflict, false));
        assertEquals(doc("c-mine"), DraftRebase.resolve(conflict, true));
    }

    @Test
    void deletionsOnDiskAndInTheDraft() {
        Map<Identifier, JsonObject> base = Map.of(A, doc("a"), B, doc("b"));
        Map<Identifier, JsonObject> fresh = Map.of(B, doc("b2"));
        Map<Identifier, JsonObject> draft = Map.of(A, doc("a"));
        DraftRebase.Result result = DraftRebase.rebase(base, fresh, draft, Map.of());
        assertTrue(result.changes().get(A.toString()).isJsonNull(), "a file deleted on disk leaves the draft");
        assertEquals(1, result.conflicts().size(), "a quest deleted in the draft but changed on disk conflicts");
        assertNull(result.conflicts().getFirst().mine());
    }

    @Test
    void openConflictsAreKeptUntilBothSidesAgree() {
        Map<Identifier, JsonObject> base = Map.of(C, doc("c-file"));
        Map<Identifier, JsonObject> draft = Map.of(C, doc("c-mine"));
        DraftRebase.Conflict open = new DraftRebase.Conflict(C, doc("c"), doc("c-mine"), doc("c-file"));
        DraftRebase.Result again = DraftRebase.rebase(base, Map.of(C, doc("c-file2")), draft, Map.of(C, open));
        assertEquals(doc("c-file2"), again.conflicts().getFirst().file(), "a second change updates the open conflict");
        assertEquals(doc("c"), again.conflicts().getFirst().base());
        DraftRebase.Result agreed = DraftRebase.rebase(base, Map.of(C, doc("c-mine")), draft, Map.of(C, open));
        assertTrue(agreed.conflicts().isEmpty());
        DraftRebase.Result unchanged = DraftRebase.rebase(base, base, draft, Map.of(C, open));
        assertEquals(1, unchanged.conflicts().size(), "an undecided conflict stays open while nothing changes");
    }

    @Test
    void textDiffMarksChangedLines() {
        List<TextDiff.Line> diff = TextDiff.diff("a\nb\nc", "a\nx\nc\nd");
        assertEquals(List.of(
                new TextDiff.Line(TextDiff.Kind.SAME, "a"),
                new TextDiff.Line(TextDiff.Kind.REMOVED, "b"),
                new TextDiff.Line(TextDiff.Kind.ADDED, "x"),
                new TextDiff.Line(TextDiff.Kind.SAME, "c"),
                new TextDiff.Line(TextDiff.Kind.ADDED, "d")), diff);
        assertTrue(TextDiff.diff("", "").isEmpty());
    }
}
