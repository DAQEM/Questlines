package com.daqem.questlines.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

/**
 * The one draft of the merged book documents that all open editors share, with the conflicts left by the last rebase
 * onto changed book files. The token changes with every new draft, so requests made against an old one are refused.
 */
final class SharedDraft {

    final String token = UUID.randomUUID().toString();
    final Map<Identifier, JsonObject> documents;
    final Map<Identifier, DraftRebase.Conflict> conflicts = new LinkedHashMap<>();

    private SharedDraft(Map<Identifier, JsonObject> documents) {
        this.documents = documents;
    }

    /** A new draft on a deep copy of {@code documents}. */
    static SharedDraft of(Map<Identifier, JsonObject> documents) {
        return new SharedDraft(copy(documents));
    }

    static Map<Identifier, JsonObject> copy(Map<Identifier, JsonObject> documents) {
        Map<Identifier, JsonObject> copy = new LinkedHashMap<>();
        documents.forEach((id, doc) -> copy.put(id, doc.deepCopy()));
        return copy;
    }

    /** Applies sparse document changes: an object replaces the document, null deletes it. */
    void apply(JsonObject changes) {
        for (var entry : changes.entrySet()) {
            Identifier id = Identifier.parse(entry.getKey());
            if (entry.getValue().isJsonNull()) {
                documents.remove(id);
            } else {
                documents.put(id, entry.getValue().getAsJsonObject().deepCopy());
            }
        }
    }

    /** Moves the draft from {@code base} to {@code fresh}, replacing the conflicts with the rebase's. */
    DraftRebase.Result rebase(Map<Identifier, JsonObject> base, Map<Identifier, JsonObject> fresh) {
        DraftRebase.Result result = DraftRebase.rebase(base, fresh, documents, conflicts);
        apply(result.changes());
        conflicts.clear();
        result.conflicts().forEach(conflict -> conflicts.put(conflict.id(), conflict));
        return result;
    }

    /** {@code id|…} of the conflicts, for tests. */
    String describeConflicts() {
        StringBuilder out = new StringBuilder();
        conflicts.keySet().forEach(id -> out.append(id).append('|'));
        return out.toString();
    }

    JsonArray conflictsJson() {
        JsonArray list = new JsonArray();
        conflicts.values().forEach(conflict -> list.add(conflict.toJson()));
        return list;
    }

    /**
     * What {@link #applyChanges} did: the changes applied to the draft, and for documents held by another editor the draft's own
     * copy (to send back) and the holder's name.
     */
    record ApplyResult(JsonObject applied, JsonObject refused, Map<Identifier, String> holders) {
    }

    /** The document ids of an editor's changes, which must each map to an object or null. */
    static List<Identifier> documentIds(JsonObject changes) {
        List<Identifier> ids = new ArrayList<>();
        for (var entry : changes.entrySet()) {
            Identifier id = Identifier.tryParse(entry.getKey());
            if (id == null) {
                throw new IllegalArgumentException("Invalid document id " + entry.getKey());
            }
            if (!entry.getValue().isJsonNull() && !entry.getValue().isJsonObject()) {
                throw new IllegalArgumentException("Document " + id + " must be an object");
            }
            ids.add(id);
        }
        return ids;
    }

    /** Applies the changes of {@code ids} except those in {@code held}, which are refused. */
    ApplyResult applyChanges(JsonObject changes, List<Identifier> ids, Set<Identifier> held, Function<Identifier, String> holderName) {
        JsonObject applied = new JsonObject();
        JsonObject refused = new JsonObject();
        Map<Identifier, String> holders = new HashMap<>();
        for (Identifier id : ids) {
            if (held.contains(id)) {
                JsonObject doc = documents.get(id);
                refused.add(id.toString(), doc == null ? JsonNull.INSTANCE : doc.deepCopy());
                holders.put(id, holderName.apply(id));
            } else {
                applied.add(id.toString(), changes.get(id.toString()));
            }
        }
        apply(applied);
        return new ApplyResult(applied, refused, holders);
    }
}
