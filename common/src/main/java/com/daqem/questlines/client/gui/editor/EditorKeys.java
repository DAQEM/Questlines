package com.daqem.questlines.client.gui.editor;

import com.daqem.questlines.client.BookKeys;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.input.KeyEvent;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * The editor's keyboard shortcuts while no text field has focus: history, publish, clipboard, selection, the
 * packmaker tools, fitting the view and nudging the selection with the arrow keys (finer with Shift).
 */
final class EditorKeys {

    /** A key test and what it does; the first matching shortcut wins. */
    private record Shortcut(Predicate<KeyEvent> matches, Consumer<KeyEvent> action) {
    }

    private final List<Shortcut> shortcuts;

    EditorKeys(EditorScreen screen, EditorActions actions) {
        this.shortcuts = List.of(
                new Shortcut(BookKeys.EDITOR_UNDO::matches, event -> screen.travel(event.hasShiftDown())),
                new Shortcut(BookKeys.EDITOR_REDO::matches, event -> screen.travel(true)),
                new Shortcut(BookKeys.EDITOR_PUBLISH::matches, event -> actions.publish()),
                new Shortcut(BookKeys.EDITOR_DUPLICATE::matches, event -> actions.duplicateSelection(1, 1)),
                new Shortcut(BookKeys.EDITOR_GENERATE::matches, event -> screen.openBulkGenerate()),
                new Shortcut(BookKeys.EDITOR_STATS::matches, event -> actions.toggleStats()),
                new Shortcut(BookKeys.EDITOR_FIND::matches, event -> FindReplaceDialog.open(screen)),
                new Shortcut(BookKeys.EDITOR_TEMPLATES::matches, event -> actions.openTemplates(screen.ui.mouseX, screen.ui.mouseY)),
                new Shortcut(KeyEvent::isCopy, event -> actions.copySelection(false)),
                new Shortcut(KeyEvent::isCut, event -> actions.copySelection(true)),
                new Shortcut(KeyEvent::isPaste, event -> actions.paste()),
                new Shortcut(KeyEvent::isSelectAll, event -> actions.selectAll()),
                new Shortcut(event -> BookKeys.EDITOR_DELETE.matches(event) || event.key() == InputConstants.KEY_BACKSPACE,
                        event -> actions.deleteSelection()),
                new Shortcut(BookKeys.FIT::matches, event -> screen.canvas.fitToScreen()),
                new Shortcut(BookKeys.NAVIGATE_LEFT::matches, event -> actions.nudge(-step(event), 0)),
                new Shortcut(BookKeys.NAVIGATE_RIGHT::matches, event -> actions.nudge(step(event), 0)),
                new Shortcut(BookKeys.NAVIGATE_UP::matches, event -> actions.nudge(0, -step(event))),
                new Shortcut(BookKeys.NAVIGATE_DOWN::matches, event -> actions.nudge(0, step(event))),
                new Shortcut(event -> event.isEscape() && screen.getFocused() != null, event -> screen.setFocused(null)),
                new Shortcut(event -> event.isEscape() && !screen.navigation.selection().isEmpty(), event -> screen.navigation.clearSelection()));
    }

    /** Nudge distance in grid cells. */
    private static double step(KeyEvent event) {
        return event.hasShiftDown() ? 0.1 : 0.5;
    }

    /** Runs the first shortcut matching the key; returns whether there was one. */
    boolean press(KeyEvent event) {
        for (Shortcut shortcut : shortcuts) {
            if (shortcut.matches().test(event)) {
                shortcut.action().accept(event);
                return true;
            }
        }
        return false;
    }
}
