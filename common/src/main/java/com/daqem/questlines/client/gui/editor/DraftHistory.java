package com.daqem.questlines.client.gui.editor;

import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/**
 * Client-side undo history of a draft. An undo unit is a sparse set of document replacements keyed by document id;
 * JSON null deletes a document. Every applied change is also passed to the {@code send} callback, which forwards it to
 * the server draft.
 */
public final class DraftHistory {

    /** Edits with the same merge key within this many milliseconds become one undo step (typing in a field). */
    public static final long MERGE_WINDOW_MS = 1500;
    private static final int LIMIT = 200;

    private record Edit(String label, String mergeKey, long time, JsonObject before, JsonObject after) {
    }

    private final Deque<Edit> undo = new ArrayDeque<>();
    private final Deque<Edit> redo = new ArrayDeque<>();
    private final Consumer<JsonObject> send;
    private final LongSupplier clock;
    /** The draft documents, keyed by document id. */
    public final JsonObject files;

    public DraftHistory(JsonObject files, Consumer<JsonObject> send) {
        this(files, send, System::currentTimeMillis);
    }

    public DraftHistory(JsonObject files, Consumer<JsonObject> send, LongSupplier clock) {
        this.files = files;
        this.send = send;
        this.clock = clock;
    }

    public boolean canUndo() {
        return !undo.isEmpty();
    }

    public boolean canRedo() {
        return !redo.isEmpty();
    }

    /** Labels of the undo stack, newest first. */
    public List<String> labels() {
        List<String> labels = new ArrayList<>();
        undo.forEach(edit -> labels.add(edit.label()));
        return labels;
    }

    public String last() {
        return undo.isEmpty() ? "" : undo.peek().label();
    }

    public String next() {
        return redo.isEmpty() ? "" : redo.peek().label();
    }

    public boolean edit(String label, JsonObject changes) {
        return edit(label, null, changes);
    }

    /**
     * Applies changes as one undo step. Returns false when nothing changed. A non-null {@code mergeKey} merges this
     * edit into the previous one with the same key if it is recent.
     */
    public boolean edit(String label, String mergeKey, JsonObject changes) {
        JsonObject effective = new JsonObject();
        for (var entry : changes.entrySet()) {
            JsonElement current = files.get(entry.getKey());
            JsonElement value = entry.getValue();
            boolean same = value.isJsonNull() ? current == null : Objects.equals(current, value);
            if (!same) {
                effective.add(entry.getKey(), value.deepCopy());
            }
        }
        if (effective.isEmpty()) {
            return false;
        }
        JsonObject before = new JsonObject();
        for (String key : effective.keySet()) {
            JsonElement current = files.get(key);
            before.add(key, current == null ? JsonNull.INSTANCE : current.deepCopy());
        }
        apply(effective);
        long now = clock.getAsLong();
        Edit previous = undo.peek();
        if (mergeKey != null && previous != null && mergeKey.equals(previous.mergeKey()) && now - previous.time() <= MERGE_WINDOW_MS) {
            undo.pop();
            JsonObject mergedBefore = previous.before().deepCopy();
            before.entrySet().forEach(entry -> {
                if (!mergedBefore.has(entry.getKey())) {
                    mergedBefore.add(entry.getKey(), entry.getValue());
                }
            });
            JsonObject mergedAfter = previous.after().deepCopy();
            effective.entrySet().forEach(entry -> mergedAfter.add(entry.getKey(), entry.getValue()));
            undo.push(new Edit(label, mergeKey, now, mergedBefore, mergedAfter));
        } else {
            undo.push(new Edit(label, mergeKey, now, before, effective));
            if (undo.size() > LIMIT) {
                undo.removeLast();
            }
        }
        redo.clear();
        return true;
    }

    /** Undoes ({@code forward == false}) or redoes one step. Returns the label of the step, or null. */
    public @Nullable String travel(boolean forward) {
        Deque<Edit> from = forward ? redo : undo;
        if (from.isEmpty()) {
            return null;
        }
        Edit edit = from.pop();
        apply(forward ? edit.after() : edit.before());
        // A travelled step never merges with a later edit.
        (forward ? undo : redo).push(new Edit(edit.label(), null, 0, edit.before(), edit.after()));
        return edit.label();
    }

    /**
     * Applies changes that another editor or the files made, without sending them back and without an undo step. Undo and
     * redo steps that touch a changed document are dropped, since replaying them would overwrite the other change.
     * Returns the ids of documents that actually changed.
     */
    public Set<String> applyRemote(JsonObject changes) {
        Set<String> changed = new LinkedHashSet<>();
        for (var entry : changes.entrySet()) {
            JsonElement current = files.get(entry.getKey());
            JsonElement value = entry.getValue();
            if (value.isJsonNull() ? current != null : !Objects.equals(current, value)) {
                changed.add(entry.getKey());
                if (value.isJsonNull()) {
                    files.remove(entry.getKey());
                } else {
                    files.add(entry.getKey(), value.deepCopy());
                }
            }
        }
        if (!changed.isEmpty()) {
            undo.removeIf(edit -> touches(edit, changed));
            redo.removeIf(edit -> touches(edit, changed));
        }
        return changed;
    }

    private static boolean touches(Edit edit, Set<String> ids) {
        for (String id : ids) {
            if (edit.after().has(id) || edit.before().has(id)) {
                return true;
            }
        }
        return false;
    }

    private void apply(JsonObject changes) {
        send.accept(changes.deepCopy());
        for (var entry : changes.entrySet()) {
            JsonElement value = entry.getValue();
            if (value.isJsonNull()) {
                files.remove(entry.getKey());
            } else {
                files.add(entry.getKey(), value.deepCopy());
            }
        }
    }
}
