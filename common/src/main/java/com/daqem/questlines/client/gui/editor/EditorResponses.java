package com.daqem.questlines.client.gui.editor;

import com.daqem.questlines.network.ClientboundEditorPacket;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * Reads the server's editor responses: opens, replaces and closes the editor, and hands draft changes, presence,
 * conflicts, templates, problems and messages to the open one.
 */
public final class EditorResponses {

    private EditorResponses() {
    }

    public static void receive(ClientboundEditorPacket packet) {
        EditorScreen screen = EditorScreen.shownEditor(Minecraft.getInstance());
        // Draft data only applies to the draft session of the editor on screen.
        boolean ours = screen != null && screen.hasToken(packet.token());
        switch (packet.response()) {
            case ClientboundEditorPacket.Access access -> EditorScreen.allow(access.allowed());
            case ClientboundEditorPacket.Opened opened -> EditorScreen.open(packet.token(), opened);
            case ClientboundEditorPacket.Reset reset -> {
                // Another editor discarded the shared draft: continue on the fresh one.
                if (screen != null) {
                    screen.replaceWith(packet.token(), reset.draft());
                }
            }
            case ClientboundEditorPacket.Changes changes -> {
                if (ours) {
                    screen.sync.receive(JsonParser.parseString(changes.files()).getAsJsonObject(), changes.by());
                }
            }
            case ClientboundEditorPacket.Rejected rejected -> {
                if (ours) {
                    rejected(screen, rejected);
                }
            }
            case ClientboundEditorPacket.Presence presence -> {
                if (screen != null) {
                    screen.others.receive(presence);
                }
            }
            case ClientboundEditorPacket.Conflicts conflicts -> {
                if (screen != null) {
                    conflicts(screen, conflicts);
                }
            }
            case ClientboundEditorPacket.Templates templates -> {
                if (screen != null) {
                    screen.setTemplates(objects(JsonParser.parseString(templates.templates())));
                    screen.dialogChanged();
                }
            }
            case ClientboundEditorPacket.Notice notice -> tell(screen, notice.text());
            case ClientboundEditorPacket.Problems problems -> {
                if (ours) {
                    screen.sync.validated();
                    screen.problems.set(objects(JsonParser.parseString(problems.problems())));
                }
            }
            case ClientboundEditorPacket.Failed failed -> failed(screen, failed);
            case ClientboundEditorPacket.Published published -> {
                notify(Component.translatable("questlines.editor.published", published.backup()));
                EditorScreen.close(Minecraft.getInstance());
            }
            case ClientboundEditorPacket.Closed ignored -> EditorScreen.close(Minecraft.getInstance());
            case ClientboundEditorPacket.Stale ignored -> {
                notify(Component.translatable("questlines.editor.stale"));
                EditorScreen.close(Minecraft.getInstance());
            }
            case ClientboundEditorPacket.Denied ignored -> {
                EditorScreen.allow(false);
                notify(Component.translatable("questlines.editor.denied"));
                EditorScreen.close(Minecraft.getInstance());
            }
            case ClientboundEditorPacket.Busy ignored -> tell(screen, Component.translatable("questlines.editor.busy"));
        }
    }

    /** The objects of a JSON array; anything else reads as empty. */
    static List<JsonObject> objects(@Nullable JsonElement element) {
        List<JsonObject> list = new ArrayList<>();
        if (element != null && element.isJsonArray()) {
            element.getAsJsonArray().forEach(e -> {
                if (e.isJsonObject()) {
                    list.add(e.getAsJsonObject());
                }
            });
        }
        return list;
    }

    private static void rejected(EditorScreen screen, ClientboundEditorPacket.Rejected rejected) {
        screen.sync.receive(JsonParser.parseString(rejected.files()).getAsJsonObject(), null);
        Set<String> names = new TreeSet<>(rejected.holders().values());
        screen.setStatus(Component.translatable("questlines.editor.lock.refused", String.join(", ", names))
                .withStyle(ChatFormatting.GOLD));
    }

    private static void conflicts(EditorScreen screen, ClientboundEditorPacket.Conflicts conflicts) {
        boolean had = !screen.conflicts().isEmpty();
        screen.setConflicts(objects(JsonParser.parseString(conflicts.conflicts())));
        if (!had && !screen.conflicts().isEmpty()) {
            screen.setStatus(Component.translatable("questlines.editor.conflicts.found", screen.conflicts().size()).withStyle(ChatFormatting.RED));
        }
        screen.dialogChanged();
    }

    private static void failed(@Nullable EditorScreen screen, ClientboundEditorPacket.Failed failed) {
        Component message = Component.translatable("questlines.editor.error", failed.text());
        if (screen != null) {
            screen.sync.validated();
            screen.setStatus(message.copy().withStyle(ChatFormatting.RED));
        } else {
            notify(message);
        }
    }

    /** Shows a message in the editor's status line, or over the hotbar when no editor is open. */
    private static void tell(@Nullable EditorScreen screen, Component message) {
        if (screen != null) {
            screen.setStatus(message);
        } else {
            notify(message);
        }
    }

    private static void notify(Component message) {
        var player = Minecraft.getInstance().player;
        if (player != null) {
            player.sendOverlayMessage(message);
        }
    }
}
