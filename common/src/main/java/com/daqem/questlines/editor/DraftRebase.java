package com.daqem.questlines.editor;

import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Moves a draft onto new book files after they changed outside the editor (a Git pull, a hand edit, a reload). A
 * document the draft did not touch takes the new file content. A document both the draft and the files changed, to
 * different results, is a conflict: the draft keeps its version until an editor picks one.
 */
public final class DraftRebase {

    /** A document changed both in the draft ({@code mine}) and on disk ({@code file}); null means deleted. */
    public record Conflict(Identifier id, @Nullable JsonObject base, @Nullable JsonObject mine, @Nullable JsonObject file) {

        public JsonObject toJson() {
            JsonObject json = new JsonObject();
            json.addProperty("id", id.toString());
            json.add("base", base == null ? JsonNull.INSTANCE : base);
            json.add("mine", mine == null ? JsonNull.INSTANCE : mine);
            json.add("file", file == null ? JsonNull.INSTANCE : file);
            return json;
        }
    }

    /**
     * @param changes   draft changes to apply (id → document, JSON null deletes), also sent to open editors
     * @param conflicts documents that need a decision, sorted by id
     */
    public record Result(JsonObject changes, List<Conflict> conflicts) {
    }

    private DraftRebase() {
    }

    /**
     * Rebases {@code draft} from {@code base} (the files it was opened from) to {@code fresh}. Earlier conflicts that
     * are still open are carried over with the newest file content, so a decision is never lost by a second change.
     */
    public static Result rebase(Map<Identifier, JsonObject> base, Map<Identifier, JsonObject> fresh,
                                Map<Identifier, JsonObject> draft, Map<Identifier, Conflict> open) {
        Set<Identifier> ids = new LinkedHashSet<>(base.keySet());
        ids.addAll(fresh.keySet());
        ids.addAll(open.keySet());
        JsonObject changes = new JsonObject();
        Map<Identifier, Conflict> conflicts = new LinkedHashMap<>();
        for (Identifier id : ids) {
            JsonObject b = base.get(id);
            JsonObject f = fresh.get(id);
            JsonObject d = draft.get(id);
            Conflict previous = open.get(id);
            if (Objects.equals(d, f)) {
                // Both sides agree, whatever happened before.
                continue;
            }
            if (previous != null) {
                conflicts.put(id, new Conflict(id, previous.base(), d, f));
                continue;
            }
            if (Objects.equals(b, f)) {
                // Only the draft changed this document.
                continue;
            }
            if (Objects.equals(d, b)) {
                changes.add(id.toString(), f == null ? JsonNull.INSTANCE : f.deepCopy());
            } else {
                conflicts.put(id, new Conflict(id, b, d, f));
            }
        }
        List<Conflict> list = new ArrayList<>(conflicts.values());
        list.sort((x, y) -> x.id().compareTo(y.id()));
        return new Result(changes, list);
    }

    /** The document a resolution keeps: the draft's ({@code keepMine}) or the file's. */
    public static @Nullable JsonElement resolve(Conflict conflict, boolean keepMine) {
        JsonObject chosen = keepMine ? conflict.mine() : conflict.file();
        return chosen == null ? JsonNull.INSTANCE : chosen.deepCopy();
    }
}
