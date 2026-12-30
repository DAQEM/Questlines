package com.daqem.questlines.client.gui.editor;

import com.daqem.questlines.client.BookKeys;
import com.daqem.questlines.editor.DraftOps;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.uilib.gui.Theme;
import com.daqem.uilib.gui.form.Popups;
import com.google.gson.JsonObject;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/**
 * The right-click menu of the editor canvas: actions on the clicked quest and the selection, or, on empty space,
 * actions that add quests. Each entry shows its shortcut.
 */
final class EditorContextMenu {

    private final EditorScreen screen;
    private final EditorActions actions;

    EditorContextMenu(EditorScreen screen, EditorActions actions) {
        this.screen = screen;
        this.actions = actions;
    }

    void open(double x, double y) {
        QuestView quest = screen.canvas.questAt(x, y);
        List<Popups.Action> entries = quest != null ? questEntries(quest.id(), x, y) : canvasEntries(x, y);
        Popups.menu(screen, (int) x, (int) y, 170, Component.translatable("questlines.editor.menu"), Theme.DEFAULT, entries);
    }

    /** Entries for a quest, which joins the selection (or becomes it) first. */
    private List<Popups.Action> questEntries(Identifier target, double x, double y) {
        if (!screen.navigation.selection().contains(target)) {
            screen.navigation.select(target, false);
        }
        List<Popups.Action> entries = new ArrayList<>();
        entries.add(new Popups.Action(shortcut("questlines.editor.action.duplicate", BookKeys.EDITOR_DUPLICATE), () -> actions.duplicateSelection(1, 1)));
        entries.add(new Popups.Action(shortcut("questlines.editor.action.copy", "Ctrl+C"), () -> actions.copySelection(false)));
        entries.add(new Popups.Action(shortcut("questlines.editor.action.cut", "Ctrl+X"), () -> actions.copySelection(true)));
        entries.add(new Popups.Action(shortcut("questlines.editor.action.delete", BookKeys.EDITOR_DELETE), actions::deleteSelection));
        entries.add(new Popups.Action(shortcut("questlines.editor.action.save_template", BookKeys.EDITOR_TEMPLATES), () -> actions.openTemplates(x, y)));
        if (screen.others.holder(target) != null) {
            entries.add(new Popups.Action(Component.translatable("questlines.editor.lock.take_over"), () -> screen.others.takeOver(new ArrayList<>(screen.navigation.selection()))));
        }
        JsonObject doc = DraftOps.document(screen.history.files, target);
        if (doc != null) {
            for (Identifier required : DraftOps.requiredQuests(target, doc)) {
                entries.add(new Popups.Action(Component.translatable("questlines.editor.action.remove_requirement",
                        required.getPath()), () -> actions.unlink(required, target)));
            }
        }
        for (Identifier other : DraftOps.questlines(screen.history.files)) {
            if (!other.equals(screen.navigation.questline())) {
                entries.add(new Popups.Action(Component.translatable("questlines.editor.action.move_to", other.getPath()),
                        () -> actions.moveSelectionTo(other)));
            }
        }
        return entries;
    }

    private List<Popups.Action> canvasEntries(double x, double y) {
        return List.of(
                new Popups.Action(shortcut("questlines.editor.action.create", "2×Click"), () -> actions.createAt(x, y, null)),
                new Popups.Action(shortcut("questlines.editor.action.paste", "Ctrl+V"), actions::paste),
                new Popups.Action(shortcut("questlines.editor.action.bulk", BookKeys.EDITOR_GENERATE), screen::openBulkGenerate),
                new Popups.Action(shortcut("questlines.editor.action.select_all", "Ctrl+A"), actions::selectAll),
                new Popups.Action(shortcut("questlines.editor.action.fit", "F"), screen.canvas::fitToScreen),
                new Popups.Action(shortcut("questlines.editor.action.insert_template", BookKeys.EDITOR_TEMPLATES), () -> actions.openTemplates(x, y)),
                new Popups.Action(shortcut("questlines.editor.action.find", BookKeys.EDITOR_FIND), () -> FindReplaceDialog.open(screen)));
    }

    private static Component shortcut(String key, BookKeys.Binding binding) {
        return Component.translatable(key).append(Component.literal("  ").append(binding.label()).withStyle(ChatFormatting.GRAY));
    }

    private static Component shortcut(String key, String keys) {
        return Component.translatable(key).append(Component.literal("  " + keys).withStyle(ChatFormatting.GRAY));
    }
}
