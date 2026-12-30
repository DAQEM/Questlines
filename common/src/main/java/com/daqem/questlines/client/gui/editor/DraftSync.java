package com.daqem.questlines.client.gui.editor;

import com.daqem.questlines.network.ServerboundEditorPacket;
import com.google.gson.JsonObject;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.Set;

/**
 * Keeps the editor's draft in step with the server's shared draft. Local edits are collected and sent together a few
 * ticks after the last one, after which the server validates the draft and answers with its problems; edits made
 * elsewhere are applied as they arrive.
 */
final class DraftSync {

    private static final int DELAY_TICKS = 6;

    private final EditorScreen screen;
    private JsonObject pending = new JsonObject();
    private int timer = -1;
    private boolean awaitingProblems;

    DraftSync(EditorScreen screen) {
        this.screen = screen;
    }

    /** Queues local edits to be sent once editing pauses. */
    void queue(JsonObject changes) {
        changes.entrySet().forEach(entry -> pending.add(entry.getKey(), entry.getValue()));
        timer = DELAY_TICKS;
    }

    /** Sends the queued edits once the delay since the last edit has passed. */
    void tick() {
        if (timer > 0 && --timer == 0) {
            flush();
        }
    }

    void flush() {
        if (!pending.isEmpty()) {
            screen.send(new ServerboundEditorPacket.Changes(pending.toString()));
            pending = new JsonObject();
            awaitingProblems = true;
        }
        timer = -1;
    }

    /** Applies changes made by another editor ({@code by}), the files ({@code ""}) or the server (null). */
    void receive(JsonObject files, @Nullable String by) {
        Set<String> changed = screen.history.applyRemote(files);
        // Local edits not yet sent would overwrite the remote version.
        changed.forEach(pending::remove);
        if (changed.isEmpty()) {
            return;
        }
        screen.navigation.invalidateViews();
        screen.navigation.pruneSelection();
        if (by != null && by.isEmpty()) {
            screen.setStatus(Component.translatable("questlines.editor.files_changed", changed.size()));
        }
        if (shown(changed)) {
            screen.refreshLater();
        }
    }

    /** Whether the changed documents include the shown questline or a selected quest. */
    private boolean shown(Set<String> changed) {
        boolean shown = screen.navigation.questline() != null && changed.contains(screen.navigation.questline().withSuffix("/_questline").toString());
        for (Identifier id : screen.navigation.selection()) {
            shown |= changed.contains(id.toString());
        }
        return shown;
    }

    /** The server answered with problems or an error. */
    void validated() {
        awaitingProblems = false;
    }

    /** Whether edits are waiting to be sent or validated. */
    boolean validating() {
        return awaitingProblems || !pending.isEmpty();
    }
}
