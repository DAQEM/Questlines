package com.daqem.questlines.editor;

import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Soft locks of the shared draft. The first editor to select a quest holds it; other editors see who has it and can
 * take it over. When the holder deselects it, the lock passes to another editor that still has it selected. Sent
 * changes to a document held by someone else are refused, so two editors never overwrite each other's edits.
 */
public final class EditLocks {

    private final Map<UUID, Set<Identifier>> selections = new LinkedHashMap<>();
    private final Map<Identifier, UUID> owners = new HashMap<>();

    /** Replaces an editor's selection, taking free locks and passing on the ones it no longer selects. */
    public void select(UUID editor, Collection<Identifier> ids) {
        Set<Identifier> selected = new LinkedHashSet<>(ids);
        selections.put(editor, selected);
        owners.entrySet().removeIf(entry -> entry.getValue().equals(editor) && !selected.contains(entry.getKey()));
        for (Identifier id : selected) {
            owners.putIfAbsent(id, editor);
        }
        reassign();
    }

    /** Takes the locks of {@code ids} from whoever holds them. */
    public void takeOver(UUID editor, Collection<Identifier> ids) {
        for (Identifier id : ids) {
            owners.put(id, editor);
        }
        Set<Identifier> selected = selections.computeIfAbsent(editor, ignored -> new LinkedHashSet<>());
        selected.addAll(ids);
    }

    /** Forgets an editor that closed the editor or left. */
    public void remove(UUID editor) {
        selections.remove(editor);
        owners.values().removeIf(editor::equals);
        reassign();
    }

    private void reassign() {
        selections.forEach((editor, selected) -> {
            for (Identifier id : selected) {
                owners.putIfAbsent(id, editor);
            }
        });
    }

    public @Nullable UUID owner(Identifier id) {
        return owners.get(id);
    }

    /** The documents of {@code ids} that someone other than {@code editor} holds. */
    public Set<Identifier> heldByOthers(UUID editor, Collection<Identifier> ids) {
        Set<Identifier> held = new LinkedHashSet<>();
        for (Identifier id : ids) {
            UUID owner = owners.get(id);
            if (owner != null && !owner.equals(editor)) {
                held.add(id);
            }
        }
        return held;
    }

    public Set<Identifier> selection(UUID editor) {
        return selections.getOrDefault(editor, Set.of());
    }

    public Map<Identifier, UUID> owners() {
        return Map.copyOf(owners);
    }

    public void clear() {
        selections.clear();
        owners.clear();
    }
}
