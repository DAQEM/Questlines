package com.daqem.questlines.client.gui.editor;

import com.daqem.questlines.client.gui.book.BookUi;
import com.daqem.questlines.client.gui.book.QuestCanvas;
import com.daqem.questlines.client.gui.packmaker.PackmakerClient;
import com.daqem.questlines.client.gui.packmaker.StatsOverlay;
import com.daqem.questlines.editor.DraftOps;
import com.daqem.questlines.editor.Templates;
import com.daqem.questlines.network.ServerboundEditorPacket;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.uilib.gui.Theme;
import com.daqem.uilib.gui.form.Popups;
import com.google.gson.JsonObject;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The editing commands of the editor: create, delete, duplicate, copy, paste, link, move and template quests, add
 * questlines, publish and discard. Each command is one undo step and refuses quests another editor holds.
 */
final class EditorActions {

    private final EditorScreen screen;
    private double insertX = Double.NaN;
    private double insertY = Double.NaN;

    EditorActions(EditorScreen screen) {
        this.screen = screen;
    }

    private JsonObject files() {
        return screen.history.files;
    }

    // ------------------------------------------------------------------ positions

    private double gridX(double screenX) {
        return screen.canvas.canvasX(screenX) / QuestCanvas.GRID;
    }

    private double gridY(double screenY) {
        return screen.canvas.canvasY(screenY) / QuestCanvas.GRID;
    }

    private double centerX() {
        return (screen.canvas.x0 + screen.canvas.x1) / 2.0;
    }

    private double centerY() {
        return (screen.canvas.y0 + screen.canvas.y1) / 2.0;
    }

    /** The questline being edited, creating the id of a first one when the draft has none. */
    private Identifier activeQuestline() {
        return screen.navigation.questlineOr(Identifier.fromNamespaceAndPath(namespace(), "main"));
    }

    private String namespace() {
        for (String key : files().keySet()) {
            Identifier id = Identifier.tryParse(key);
            if (id != null) {
                return id.getNamespace();
            }
        }
        return "questlines";
    }

    // ------------------------------------------------------------------ locks

    /** True (with a status message) when another editor holds one of the quests. */
    boolean guard(Iterable<Identifier> ids) {
        for (Identifier id : ids) {
            String holder = screen.others.holder(id);
            if (holder != null) {
                screen.setStatus(Component.translatable("questlines.editor.lock.held", holder).withStyle(ChatFormatting.GOLD));
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ quests

    /** Applies an edit that adds documents and selects them. */
    private boolean editAndSelect(String labelKey, JsonObject changes) {
        if (!screen.edit(labelKey, changes)) {
            return false;
        }
        screen.navigation.selectOnly(changes.keySet().stream().map(Identifier::parse).toList());
        return true;
    }

    /** Creates a quest at a screen point, snapped to half cells, optionally requiring {@code requires}. */
    void createAt(double screenX, double screenY, @Nullable Identifier requires) {
        double x = Math.round(gridX(screenX) * 2) / 2.0;
        double y = Math.round(gridY(screenY) * 2) / 2.0;
        JsonObject changes = DraftOps.create(files(), activeQuestline(), x, y,
                Component.translatable("questlines.editor.new_quest").getString(), requires);
        editAndSelect("questlines.editor.action.create", changes);
    }

    void deleteSelection() {
        if (!screen.navigation.selection().isEmpty() && !guard(screen.navigation.selection())) {
            screen.edit("questlines.editor.action.delete", DraftOps.delete(files(), new ArrayList<>(screen.navigation.selection())));
        }
    }

    private Map<Identifier, JsonObject> selectedDocuments() {
        Map<Identifier, JsonObject> docs = new LinkedHashMap<>();
        for (Identifier id : screen.navigation.selection()) {
            JsonObject doc = DraftOps.document(files(), id);
            if (doc != null) {
                docs.put(id, doc);
            }
        }
        return docs;
    }

    void duplicateSelection(double dx, double dy) {
        Map<Identifier, JsonObject> docs = selectedDocuments();
        if (docs.isEmpty()) {
            return;
        }
        editAndSelect("questlines.editor.action.duplicate", DraftOps.copy(docs, files(), activeQuestline(), dx, dy));
    }

    void copySelection(boolean cut) {
        if (screen.navigation.selection().isEmpty()) {
            return;
        }
        Minecraft.getInstance().keyboardHandler.setClipboard(DraftOps.clipboard(files(), screen.navigation.selection()));
        screen.setStatus(Component.translatable("questlines.editor.copied", screen.navigation.selection().size()));
        if (cut) {
            deleteSelection();
        }
    }

    /** Pastes copied quests with their top-left quest under the mouse, or at the canvas centre. */
    void paste() {
        Map<Identifier, JsonObject> docs = DraftOps.parseClipboard(Minecraft.getInstance().keyboardHandler.getClipboard());
        if (docs.isEmpty()) {
            screen.setStatus(Component.translatable("questlines.editor.clipboard_empty"));
            return;
        }
        double minX = Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        for (JsonObject doc : docs.values()) {
            float[] p = DraftOps.position(doc);
            minX = Math.min(minX, p[0]);
            minY = Math.min(minY, p[1]);
        }
        BookUi ui = screen.ui;
        boolean overCanvas = screen.canvas.contains(ui.mouseX, ui.mouseY);
        double targetX = Math.round(gridX(overCanvas ? ui.mouseX : centerX()));
        double targetY = Math.round(gridY(overCanvas ? ui.mouseY : centerY()));
        JsonObject changes = DraftOps.copy(docs, files(), activeQuestline(), targetX - minX, targetY - minY);
        editAndSelect("questlines.editor.action.paste", changes);
    }

    /** Makes {@code to} require {@code from}, or removes that requirement when it is there. */
    void toggleLink(Identifier from, Identifier to) {
        if (guard(List.of(to))) {
            return;
        }
        JsonObject doc = DraftOps.document(files(), to);
        if (doc != null && DraftOps.requiredQuests(to, doc).contains(from)) {
            screen.edit("questlines.editor.action.unlink", DraftOps.unlink(files(), from, to));
        } else {
            screen.edit("questlines.editor.action.link", DraftOps.link(files(), from, to));
        }
    }

    void unlink(Identifier required, Identifier quest) {
        screen.edit("questlines.editor.action.unlink", DraftOps.unlink(files(), required, quest));
    }

    /** Moves the selection by a few grid cells with the arrow keys; repeated nudges merge into one undo step. */
    void nudge(double dx, double dy) {
        if (!screen.navigation.selection().isEmpty() && !guard(screen.navigation.selection())) {
            screen.edit("questlines.editor.action.move", "nudge", DraftOps.move(files(), screen.navigation.selection(), dx, dy, false), false);
        }
    }

    /** Moves the selection by a drag on the canvas, in grid cells. */
    void moveSelection(double dx, double dy, boolean snap) {
        screen.edit("questlines.editor.action.move", null, DraftOps.move(files(), screen.navigation.selection(), dx, dy, snap), false);
    }

    void selectAll() {
        screen.navigation.selectOnly(screen.navigation.views().stream().map(QuestView::id).toList());
    }

    // ------------------------------------------------------------------ questlines

    void newQuestline() {
        String ns = namespace();
        int i = 1;
        Identifier line;
        do {
            line = Identifier.fromNamespaceAndPath(ns, "questline" + (i == 1 ? "" : "_" + i));
            i++;
        } while (DraftOps.questlines(files()).contains(line));
        JsonObject doc = new JsonObject();
        doc.addProperty("title", Component.translatable("questlines.editor.new_questline").getString());
        JsonObject changes = new JsonObject();
        changes.add(line.withSuffix("/_questline").toString(), doc);
        if (screen.edit("questlines.editor.action.new_questline", changes)) {
            screen.navigation.showQuestline(line);
        }
    }

    /** Moves the selected quests to another questline; requirements on them follow to their new ids. */
    void moveSelectionTo(Identifier line) {
        Map<Identifier, JsonObject> docs = selectedDocuments();
        if (docs.isEmpty()) {
            return;
        }
        DraftOps.Moved moved = DraftOps.moveToQuestline(files(), docs, line);
        if (screen.edit("questlines.editor.action.move_to_questline", moved.changes())) {
            screen.navigation.showQuestline(line);
            screen.navigation.addToSelection(moved.fresh());
        }
    }

    // ------------------------------------------------------------------ templates

    /** Opens the template browser; templates are inserted with their top-left quest at the given screen point. */
    void openTemplates(double screenX, double screenY) {
        if (screen.canvas.contains(screenX, screenY)) {
            insertX = Math.round(gridX(screenX) * 2) / 2.0;
            insertY = Math.round(gridY(screenY) * 2) / 2.0;
        } else {
            insertX = Math.round(gridX(centerX()));
            insertY = Math.round(gridY(centerY()));
        }
        screen.send(new ServerboundEditorPacket.ListTemplates());
        EditorDialogs.templates(screen);
    }

    /** Opens the template browser inserting at the canvas centre. */
    void openTemplatesAtCenter() {
        openTemplates(centerX(), centerY());
    }

    /** Inserts a template at the point the browser was opened from, as one undo step, and selects the new quests. */
    void insertTemplate(JsonObject template) {
        JsonObject changes = Templates.insert(template, files(), activeQuestline(),
                Double.isNaN(insertX) ? 0 : insertX, Double.isNaN(insertY) ? 0 : insertY);
        if (editAndSelect("questlines.editor.action.insert_template", changes)) {
            screen.setStatus(Component.translatable("questlines.editor.template.inserted", changes.size()));
        }
    }

    /** Applies bulk generated quests as one undo step and selects them, unless the editor was closed meanwhile. */
    void applyGenerated(Identifier line, JsonObject changes) {
        if (EditorScreen.current() != screen) {
            return;
        }
        if (screen.edit("questlines.editor.action.bulk_generate", changes)) {
            screen.navigation.showQuestline(line);
            screen.navigation.selectOnly(changes.keySet().stream().map(Identifier::parse).filter(DraftOps::isQuest).toList());
            screen.setStatus(Component.translatable("questlines.bulk.applied", screen.navigation.selection().size()));
        }
    }

    /** Shows or hides the packmaker stats overlay on the canvas. */
    void toggleStats() {
        PackmakerClient.toggleStats();
        StatsOverlay.resetRefresh();
    }

    // ------------------------------------------------------------------ draft

    void publish() {
        if (!screen.conflicts().isEmpty()) {
            screen.setStatus(Component.translatable("questlines.editor.error.conflicts").withStyle(ChatFormatting.RED));
            EditorDialogs.conflicts(screen);
            return;
        }
        screen.sync.flush();
        screen.send(new ServerboundEditorPacket.Publish());
        screen.setStatus(Component.translatable("questlines.editor.publishing"));
    }

    void discard() {
        int others = screen.others.list().size();
        Component confirm = others == 0 ? Component.translatable("questlines.editor.discard.confirm")
                : Component.translatable("questlines.editor.discard.confirm_shared", others);
        Popups.menu(screen, screen.width / 2 - 80, screen.height / 2 - 30, 160, confirm,
                Theme.DEFAULT, List.of(
                        new Popups.Action(Component.translatable("questlines.editor.discard.yes").withStyle(ChatFormatting.RED),
                                () -> screen.send(new ServerboundEditorPacket.Discard())),
                        new Popups.Action(Component.translatable("gui.cancel"), () -> {
                        })));
    }
}
