package com.daqem.questlines.client.gui.book;

import com.daqem.questlines.client.data.ClientQuestData;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.network.view.QuestlineView;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * What the book shows: the open questline, the selected quest whose details the panel shows, and the history of
 * opened quests. Selecting a quest narrows the visible canvas to the left of the detail panel; focusing a quest also
 * switches to its questline and centers the view on it.
 */
final class BookSelection {

    private final QuestCanvas canvas;
    private final BookFrame frame;
    private final Runnable onQuestlineChange;
    private final BookHistory history = new BookHistory();
    private @Nullable Identifier selected;

    /** @param onQuestlineChange called when another questline opens, which closes the detail panel at once */
    BookSelection(QuestCanvas canvas, BookFrame frame, Runnable onQuestlineChange) {
        this.canvas = canvas;
        this.frame = frame;
        this.onQuestlineChange = onQuestlineChange;
    }

    @Nullable Identifier selected() {
        return selected;
    }

    void deselect() {
        selected = null;
    }

    /** The questline if the book has it, otherwise the first questline, or null for an empty book. */
    static @Nullable Identifier validQuestline(@Nullable Identifier line) {
        List<QuestlineView> lines = ClientQuestData.questlines();
        for (QuestlineView view : lines) {
            if (view.id().equals(line)) {
                return line;
            }
        }
        return lines.isEmpty() ? null : lines.getFirst().id();
    }

    /** The questline the book opens at: the focused quest's, or the one shown last. */
    private static @Nullable Identifier startQuestline(@Nullable Identifier focus) {
        if (focus != null) {
            QuestView quest = ClientQuestData.quest(focus);
            if (quest != null) {
                return quest.questline();
            }
        }
        return BookSession.questline;
    }

    /**
     * The questline whose theme the book opens with, or null for the home page: where it was left, and on the
     * session's first visit without a quest to focus.
     */
    static @Nullable Identifier openingQuestline(@Nullable Identifier focus) {
        boolean home = BookSession.home || BookSession.questline == null && focus == null;
        return home ? null : validQuestline(startQuestline(focus));
    }

    /** Opens the book at its start questline and the quest to focus, landing on the home page on the first visit. */
    void open(@Nullable Identifier focus) {
        if (BookSession.questline == null && focus == null) {
            // First time the book opens this session: land on the overview.
            BookSession.home = true;
        }
        selectQuestline(validQuestline(startQuestline(focus)));
        if (focus != null) {
            focus(focus, true);
        }
    }

    /** The questline the canvas shows, or null. */
    @Nullable QuestlineView currentQuestline() {
        Identifier id = canvas.questline();
        for (QuestlineView view : ClientQuestData.questlines()) {
            if (view.id().equals(id)) {
                return view;
            }
        }
        return null;
    }

    /** Loads a questline into the canvas, deselecting the quest when it is another one, and remembers it. */
    void selectQuestline(@Nullable Identifier line) {
        if (line == null) {
            return;
        }
        if (!line.equals(canvas.questline())) {
            selected = null;
            onQuestlineChange.run();
            canvas.visibleX1 = canvas.x1;
            canvas.load(line);
        }
        BookSession.questline = line;
    }

    /** Leaves the home page for a questline's graph or list. */
    void openQuestline(Identifier line) {
        BookSession.home = false;
        selectQuestline(line);
    }

    void showHome() {
        BookSession.home = true;
        selected = null;
    }

    /** Selects a quest, switching to its questline and centering the view on it. */
    void focus(Identifier questId, boolean recordHistory) {
        QuestView quest = ClientQuestData.quest(questId);
        if (quest == null) {
            return;
        }
        BookSession.home = false;
        selectQuestline(quest.questline());
        select(questId, recordHistory);
        canvas.centerOn(quest);
    }

    /** Selects a quest, moving the view only as far as needed when it is in the open questline. */
    void openQuest(Identifier questId) {
        QuestView quest = ClientQuestData.quest(questId);
        if (quest == null) {
            return;
        }
        BookSession.home = false;
        if (!quest.questline().equals(canvas.questline())) {
            focus(questId, true);
            return;
        }
        select(questId, true);
        canvas.ensureVisible(quest);
    }

    /** Selects a quest of the open questline, marks it seen, and narrows the visible canvas for the detail panel. */
    void select(Identifier questId, boolean recordHistory) {
        selected = questId;
        NewMarkers.markSeen(ClientQuestData.quest(questId));
        if (recordHistory) {
            history.record(questId);
        }
        canvas.visibleX1 = canvas.x1 - frame.panelWidth;
    }

    boolean canGoBack() {
        return history.canGoBack();
    }

    boolean canGoForward() {
        return history.canGoForward();
    }

    void goBack() {
        Identifier quest = history.back();
        if (quest != null) {
            focus(quest, false);
        }
    }

    void goForward() {
        Identifier quest = history.forward();
        if (quest != null) {
            focus(quest, false);
        }
    }

    /** Cycles cleanly through all claimable, available and active quests across the book. */
    void jumpToNext() {
        BookNavigation.NextTarget next = nextTarget();
        if (next != null) {
            focus(next.quest().id(), true);
        }
    }

    /** The quest {@link #jumpToNext} would open, or null when nothing is left to do. */
    BookNavigation.@Nullable NextTarget nextTarget() {
        List<QuestView> ring = BookNavigation.actionableRing(
                ClientQuestData.questlines(),
                ClientQuestData.categories(),
                ClientQuestData::questsIn,
                ClientQuestData::state);
        return BookNavigation.findNext(ring, ClientQuestData::state, canvas.questline(), selected);
    }

    /** After new book data: keeps a questline that still exists, and drops a selection that is gone or moved away. */
    void onDataChanged() {
        Identifier line = validQuestline(canvas.questline());
        if (line != null && !line.equals(canvas.questline())) {
            selectQuestline(line);
        } else {
            canvas.refresh();
        }
        if (selected != null) {
            QuestView quest = ClientQuestData.quest(selected);
            if (quest == null || !quest.questline().equals(canvas.questline())) {
                selected = null;
            }
        }
    }
}
