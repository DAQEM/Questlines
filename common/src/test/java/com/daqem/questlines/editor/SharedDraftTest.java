package com.daqem.questlines.editor;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class SharedDraftTest {

    private static final Identifier A = Identifier.parse("pack:line/a");
    private static final Identifier B = Identifier.parse("pack:line/b");

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    private static Map<Identifier, JsonObject> docs(Object... pairs) {
        Map<Identifier, JsonObject> docs = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            docs.put((Identifier) pairs[i], json((String) pairs[i + 1]));
        }
        return docs;
    }

    @Test
    void aDraftIsADeepCopyWithItsOwnToken() {
        Map<Identifier, JsonObject> live = docs(A, "{ \"title\": \"A\" }");
        SharedDraft draft = SharedDraft.of(live);
        live.get(A).addProperty("title", "changed");
        assertEquals("A", draft.documents.get(A).get("title").getAsString());
        assertNotEquals(draft.token, SharedDraft.of(live).token);
        assertTrue(draft.conflicts.isEmpty());
        assertEquals("", draft.describeConflicts());
        assertEquals(0, draft.conflictsJson().size());
    }

    @Test
    void applyReplacesAndDeletesDocuments() {
        SharedDraft draft = SharedDraft.of(docs(A, "{ \"title\": \"A\" }", B, "{ \"title\": \"B\" }"));
        JsonObject changes = json("{ \"pack:line/a\": null, \"pack:line/b\": { \"title\": \"B2\" }, \"pack:line/c\": { \"title\": \"C\" } }");
        draft.apply(changes);
        assertFalse(draft.documents.containsKey(A));
        assertEquals("B2", draft.documents.get(B).get("title").getAsString());
        assertEquals("C", draft.documents.get(Identifier.parse("pack:line/c")).get("title").getAsString());
        changes.getAsJsonObject("pack:line/b").addProperty("title", "later");
        assertEquals("B2", draft.documents.get(B).get("title").getAsString(), "applied documents are copies");
    }

    @Test
    void documentIdsAreCheckedBeforeApplying() {
        assertEquals(List.of(A, B), SharedDraft.documentIds(json("{ \"pack:line/a\": {}, \"pack:line/b\": null }")));
        IllegalArgumentException id = assertThrows(IllegalArgumentException.class, () -> SharedDraft.documentIds(json("{ \"Bad Id\": {} }")));
        assertEquals("Invalid document id Bad Id", id.getMessage());
        IllegalArgumentException value = assertThrows(IllegalArgumentException.class, () -> SharedDraft.documentIds(json("{ \"pack:a\": 3 }")));
        assertEquals("Document pack:a must be an object", value.getMessage());
    }

    @Test
    void applyChangesRefusesDocumentsOthersHold() {
        SharedDraft draft = SharedDraft.of(docs(A, "{ \"title\": \"A\" }"));
        JsonObject changes = json("{ \"pack:line/a\": { \"title\": \"mine\" }, \"pack:line/b\": { \"title\": \"new\" } }");
        Identifier held = Identifier.parse("pack:line/x");
        SharedDraft.ApplyResult result = draft.applyChanges(changes, List.of(A, B), Set.of(A), id -> "Alex");
        assertEquals(json("{ \"pack:line/b\": { \"title\": \"new\" } }"), result.applied());
        assertEquals(json("{ \"pack:line/a\": { \"title\": \"A\" } }"), result.refused(), "the draft's copy goes back to the editor");
        assertEquals(Map.of(Identifier.parse("pack:line/a"), "Alex"), result.holders());
        assertEquals("A", draft.documents.get(A).get("title").getAsString());
        assertEquals("new", draft.documents.get(B).get("title").getAsString());

        SharedDraft.ApplyResult missing = draft.applyChanges(json("{ \"pack:line/x\": {} }"), List.of(held), Set.of(held), id -> "Sam");
        assertTrue(missing.refused().get("pack:line/x").isJsonNull(), "a document the draft lacks is refused as null");
    }

    @Test
    void rebaseFollowsTheFilesAndRecordsConflicts() {
        Map<Identifier, JsonObject> base = docs(A, "{ \"title\": \"A\" }", B, "{ \"title\": \"B\" }");
        SharedDraft draft = SharedDraft.of(base);
        draft.apply(json("{ \"pack:line/b\": { \"title\": \"mine\" } }"));
        Map<Identifier, JsonObject> fresh = docs(A, "{ \"title\": \"A from file\" }", B, "{ \"title\": \"B from file\" }");

        DraftRebase.Result result = draft.rebase(base, fresh);
        assertEquals("A from file", draft.documents.get(A).get("title").getAsString(), "untouched documents follow the files");
        assertEquals("mine", draft.documents.get(B).get("title").getAsString(), "edited documents keep the draft's version");
        assertEquals(List.of(B), result.conflicts().stream().map(DraftRebase.Conflict::id).toList());
        assertEquals("pack:line/b|", draft.describeConflicts());
        assertEquals("pack:line/b", draft.conflictsJson().get(0).getAsJsonObject().get("id").getAsString());

        draft.apply(json("{ \"pack:line/b\": { \"title\": \"B from file\" } }"));
        draft.rebase(fresh, fresh);
        assertEquals("", draft.describeConflicts(), "conflicts clear once both sides agree");
    }
}
