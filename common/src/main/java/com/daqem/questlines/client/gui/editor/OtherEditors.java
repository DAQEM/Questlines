package com.daqem.questlines.client.gui.editor;

import com.daqem.questlines.network.ClientboundEditorPacket;
import com.daqem.questlines.network.ServerboundEditorPacket;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * The other editors working on the shared draft: their names, outline colours and selections, and the soft locks they
 * hold on quests. Also tells the server this editor's own questline and selection, and takes quests over.
 */
final class OtherEditors {

    private final EditorScreen screen;
    private final UUID you;
    private List<ClientboundEditorPacket.Editor> list = List.of();
    /** Soft locks of the shared draft: quest → editor holding it. */
    private Map<Identifier, UUID> locks = Map.of();
    private @Nullable ServerboundEditorPacket.Select sent;

    OtherEditors(EditorScreen screen, UUID you) {
        this.screen = screen;
        this.you = you;
    }

    List<ClientboundEditorPacket.Editor> list() {
        return list;
    }

    /** Reads a presence update; the inspector is rebuilt when a lock on a selected quest changed hands. */
    void receive(ClientboundEditorPacket.Presence presence) {
        Map<Identifier, UUID> held = presence.locks();
        boolean lockChanged = false;
        for (Identifier id : screen.navigation.selection()) {
            lockChanged |= !Objects.equals(holder(id, locks), holder(id, held));
        }
        list = presence.editors().stream().filter(editor -> !editor.id().equals(you)).toList();
        locks = held;
        if (lockChanged) {
            screen.refreshLater();
        }
    }

    /** The name of the other editor holding a quest, or null when it is free or yours. */
    @Nullable String holder(Identifier id) {
        return holder(id, locks);
    }

    private @Nullable String holder(Identifier id, Map<Identifier, UUID> held) {
        UUID owner = held.get(id);
        if (owner == null || owner.equals(you)) {
            return null;
        }
        for (ClientboundEditorPacket.Editor other : list) {
            if (other.id().equals(owner)) {
                return other.name();
            }
        }
        return "?";
    }

    /** Takes quests over from the editors holding them. */
    void takeOver(List<Identifier> ids) {
        screen.send(new ServerboundEditorPacket.TakeOver(List.copyOf(ids)));
        // Show the form right away; the server confirms with a presence update.
        Map<Identifier, UUID> held = new HashMap<>(locks);
        ids.forEach(id -> held.put(id, you));
        locks = held;
        screen.rebuild();
    }

    /** Tells the server this editor's questline and selection when they changed since last time. */
    void sync() {
        ServerboundEditorPacket.Select select = new ServerboundEditorPacket.Select(Optional.ofNullable(screen.navigation.questline()),
                List.copyOf(screen.navigation.selection()));
        if (!select.equals(sent)) {
            sent = select;
            screen.send(select);
        }
    }

    /** Adds the other editors, their selection outlines and the quests they hold to a test state report. */
    void describe(JsonObject state) {
        JsonArray editors = new JsonArray();
        JsonArray outlines = new JsonArray();
        for (ClientboundEditorPacket.Editor other : list) {
            editors.add(other.name());
            other.selection().forEach(id -> outlines.add(other.name() + ":" + id));
        }
        state.add("others", editors);
        state.add("outlines", outlines);
        JsonArray held = new JsonArray();
        locks.keySet().stream().filter(id -> holder(id) != null).map(Identifier::toString).sorted().forEach(held::add);
        state.add("held", held);
    }
}
