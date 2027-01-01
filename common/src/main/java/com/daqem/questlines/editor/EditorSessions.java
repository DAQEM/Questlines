package com.daqem.questlines.editor;

import com.daqem.questlines.network.ClientboundEditorPacket;
import com.daqem.questlines.network.ServerboundEditorPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

/**
 * The editors that have the shared draft open: who they are, the colour they are outlined in, the questline they look
 * at and the quests they hold through {@link EditLocks}. Server thread only.
 */
final class EditorSessions {

    /** Outline colours of editors, in the order they join. */
    private static final int[] COLORS = {0xFF4FC3F7, 0xFFFF8A65, 0xFF81C784, 0xFFBA68C8, 0xFFFFD54F, 0xFFF06292, 0xFF4DB6AC, 0xFFA1887F};

    static final class Session {
        final UUID id;
        final String name;
        final int color;
        Optional<Identifier> questline = Optional.empty();
        /** Counts opens, so a close sent by an editor screen that was already replaced cannot end the new one. */
        int serial;

        Session(UUID id, String name, int color) {
            this.id = id;
            this.name = name;
            this.color = color;
        }
    }

    private final Map<UUID, Session> sessions = new LinkedHashMap<>();
    private final EditLocks locks = new EditLocks();
    private int serials;

    /** The player's session, created on their first open; every open gets a new serial. */
    Session open(ServerPlayer player) {
        return open(player.getUUID(), player.getScoreboardName());
    }

    /** {@link #open(ServerPlayer)} by the player's id and name. */
    Session open(UUID player, String name) {
        Session session = sessions.get(player);
        if (session == null) {
            session = new Session(player, name, freeColor());
            sessions.put(player, session);
        }
        session.serial = ++serials;
        return session;
    }

    private int freeColor() {
        for (int color : COLORS) {
            if (sessions.values().stream().noneMatch(session -> session.color == color)) {
                return color;
            }
        }
        return COLORS[sessions.size() % COLORS.length];
    }

    @Nullable Session get(UUID player) {
        return sessions.get(player);
    }

    boolean contains(UUID player) {
        return sessions.containsKey(player);
    }

    boolean isEmpty() {
        return sessions.isEmpty();
    }

    /** A copy of the editors' ids, safe to iterate while sessions change. */
    List<UUID> ids() {
        return List.copyOf(sessions.keySet());
    }

    /** Ends a session and releases its locks. Returns whether the player had the editor open. */
    boolean remove(UUID player) {
        if (sessions.remove(player) == null) {
            return false;
        }
        locks.remove(player);
        return true;
    }

    void clear() {
        sessions.clear();
        locks.clear();
    }

    /** The documents of {@code ids} that an editor other than {@code player} holds. */
    Set<Identifier> heldByOthers(UUID player, Collection<Identifier> ids) {
        return locks.heldByOthers(player, ids);
    }

    /** The name of the editor holding a document, or {@code ?}. */
    String holderName(Identifier id) {
        Session owner = sessions.get(locks.owner(id));
        return owner == null ? "?" : owner.name;
    }

    /** Updates the questline an editor looks at and the quests it has selected, which it then holds when free. */
    void select(Session session, ServerboundEditorPacket.Select select) {
        session.questline = select.questline();
        locks.select(session.id, select.selection());
    }

    /** Takes the quests from whoever holds them. Returns the quests each previous holder lost. */
    Map<UUID, List<String>> takeOver(Session session, List<Identifier> quests) {
        Map<UUID, List<String>> previous = new HashMap<>();
        for (Identifier id : quests) {
            UUID owner = locks.owner(id);
            if (owner != null && !owner.equals(session.id)) {
                previous.computeIfAbsent(owner, ignored -> new ArrayList<>()).add(id.toString());
            }
        }
        locks.takeOver(session.id, quests);
        return previous;
    }

    /** Every editor with its colour, questline and selection, and the lock holder of every held quest. */
    ClientboundEditorPacket.Presence presence() {
        List<ClientboundEditorPacket.Editor> editors = new ArrayList<>();
        for (Session session : sessions.values()) {
            editors.add(new ClientboundEditorPacket.Editor(session.id, session.name, session.color, session.questline,
                    List.copyOf(locks.selection(session.id))));
        }
        return new ClientboundEditorPacket.Presence(editors, Map.copyOf(locks.owners()));
    }

    /** {@code editors=name|… locks=name:id|…}, for tests. */
    String describe() {
        StringBuilder out = new StringBuilder("editors=");
        sessions.values().forEach(session -> out.append(session.name).append('|'));
        out.append(" locks=");
        new TreeMap<>(locks.owners()).forEach((id, owner) -> {
            Session session = sessions.get(owner);
            out.append(session == null ? owner : session.name).append(':').append(id).append('|');
        });
        return out.toString();
    }
}
