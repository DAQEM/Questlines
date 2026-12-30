package com.daqem.questlines.client.gui.editor;

import com.daqem.questlines.book.parse.BookParser;
import com.daqem.questlines.client.gui.book.BookSession;
import com.daqem.questlines.editor.DraftOps;
import com.daqem.questlines.network.view.QuestView;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Where the editor is: the questline on the canvas, the selected quests and the canvas's views of that questline's
 * quests as the draft has them. Changes to the selection and the questline rebuild the screen's widgets, so the
 * inspector, the canvas and the presence sent to other editors follow.
 */
final class EditorNavigation {

    private final EditorScreen screen;
    private @Nullable Identifier questline;
    private final Set<Identifier> selection = new LinkedHashSet<>();
    private List<QuestView> views = List.of();
    private boolean viewsDirty = true;

    /** Starts on the questline the book showed last when the draft has it, else on the draft's first questline. */
    EditorNavigation(EditorScreen screen) {
        this.screen = screen;
        List<Identifier> lines = DraftOps.questlines(screen.history.files);
        Identifier shown = BookSession.lastQuestline();
        questline = shown != null && lines.contains(shown) ? shown : lines.isEmpty() ? null : lines.getFirst();
    }

    // ------------------------------------------------------------------ selection

    /**
     * The selected quests, in the order they were selected. Changes go through {@link #select}, {@link #selectOnly},
     * {@link #addToSelection} and {@link #clearSelection}.
     */
    Set<Identifier> selection() {
        return Collections.unmodifiableSet(selection);
    }

    void select(@Nullable Identifier id, boolean toggle) {
        if (!toggle) {
            selection.clear();
            if (id != null) {
                selection.add(id);
            }
        } else if (id != null && !selection.remove(id)) {
            selection.add(id);
        }
        screen.rebuild();
    }

    /** Replaces the selection with {@code ids}. */
    void selectOnly(Collection<Identifier> ids) {
        selection.clear();
        selection.addAll(ids);
        screen.rebuild();
    }

    void addToSelection(Collection<Identifier> ids) {
        selection.addAll(ids);
        screen.rebuild();
    }

    void clearSelection() {
        selection.clear();
        screen.rebuild();
    }

    /** Drops selected quests the draft no longer has. Does not rebuild; the caller refreshes when the view changed. */
    void pruneSelection() {
        selection.removeIf(id -> !screen.history.files.has(id.toString()));
    }

    // ------------------------------------------------------------------ shown questline

    /** The questline on the canvas, or null while the draft has none. */
    @Nullable Identifier questline() {
        return questline;
    }

    /** The questline on the canvas; in a draft without one, {@code fallback} becomes it for the first quest. */
    Identifier questlineOr(Identifier fallback) {
        if (questline == null) {
            questline = fallback;
        }
        return questline;
    }

    void showQuestline(Identifier line) {
        if (!line.equals(questline)) {
            screen.canvas.save();
            questline = line;
            selection.clear();
            viewsDirty = true;
            refreshViews();
            BookSession.Camera camera = BookSession.camera(line);
            screen.canvas.editing(line);
            if (camera == null) {
                screen.canvas.fitToScreen();
            }
            screen.rebuild();
        }
    }

    /**
     * Shows the questline of a quest with that quest selected and centered, or the questline of a questline
     * document with nothing selected. Returns false for other documents and those the draft does not have.
     */
    boolean jumpTo(@Nullable Identifier document) {
        if (document == null || !screen.history.files.has(document.toString())) {
            return false;
        }
        if (DraftOps.isQuest(document)) {
            showQuestline(BookParser.questlineIdOf(document));
            select(document, false);
            views.stream().filter(v -> v.id().equals(document)).findFirst().ifPresent(screen.canvas::centerOn);
        } else if (document.getPath().endsWith("/" + BookParser.QUESTLINE_FILE)) {
            showQuestline(BookParser.questlineIdOf(document));
            selection.clear();
        } else {
            return false;
        }
        return true;
    }

    // ------------------------------------------------------------------ canvas views

    /** The quests of the shown questline as the draft has them now. */
    List<QuestView> views() {
        return views;
    }

    /** Makes the canvas read the draft again before the next frame. */
    void invalidateViews() {
        viewsDirty = true;
    }

    /** Reads the shown questline's quests from the draft into the canvas, when the draft or the questline changed. */
    void refreshViews() {
        if (!viewsDirty) {
            return;
        }
        viewsDirty = false;
        views = questline == null ? List.of() : DraftPreview.views(screen.history.files, questline);
        showViews();
    }

    /** Puts the current views and selection on the canvas, for example again after a move preview changed them. */
    void showViews() {
        screen.canvas.preview(views, selection);
    }

    /** Points the canvas at the shown questline after a layout, fitting it to the screen the first time without a saved camera. */
    void layoutCanvas() {
        if (questline != null) {
            boolean first = screen.canvas.questline() == null;
            screen.canvas.editing(questline);
            viewsDirty = true;
            refreshViews();
            if (first && BookSession.camera(questline) == null) {
                screen.canvas.fitToScreen();
            }
        }
        viewsDirty = true;
        refreshViews();
    }
}
