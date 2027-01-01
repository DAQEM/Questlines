package com.daqem.questlines.client.gui.book;

import com.daqem.questlines.client.BookKeys;
import com.daqem.questlines.client.QuestlinesClient;
import com.daqem.questlines.client.data.ClientQuestData;
import com.daqem.questlines.client.gui.QuestlineCompleteCard;
import com.daqem.questlines.network.view.QuestView;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * The book's keys. Tab and Shift+Tab move through the buttons, entries and chips; the arrow keys move through the
 * controls while one is focused, step through the quests in the list view, and in the graph follow dependency lines
 * or jump to the nearest quest in that direction; Enter presses or opens what has focus. The other keys are the
 * {@link BookKeys} shortcuts. Every move is narrated.
 */
final class BookKeyboard {

    private final BookUi ui;
    private final QuestCanvas canvas;
    private final QuestListView list;
    private final BookSelection selection;
    private final BookSearch search;
    private final ThemeMenu themeMenu;
    private final Consumer<Component> narrate;
    private final Runnable toggleListView;
    private final BooleanSupplier showRecipes;
    private final Runnable close;
    /** Quest the arrow keys moved to in the graph or list; Enter opens it. */
    @Nullable Identifier quest;
    /** Set by the search key, so the character it types does not land in the search box. */
    private boolean ignoreTextInput;

    /**
     * @param narrate     reads where the focus went to the player
     * @param showRecipes opens the recipes of the hovered item; returns whether a recipe viewer did
     * @param close       closes the book
     */
    BookKeyboard(BookUi ui, QuestCanvas canvas, QuestListView list, BookSelection selection, BookSearch search, ThemeMenu themeMenu,
                 Consumer<Component> narrate, Runnable toggleListView, BooleanSupplier showRecipes, Runnable close) {
        this.ui = ui;
        this.canvas = canvas;
        this.list = list;
        this.selection = selection;
        this.search = search;
        this.themeMenu = themeMenu;
        this.narrate = narrate;
        this.toggleListView = toggleListView;
        this.showRecipes = showRecipes;
        this.close = close;
    }

    /** The direction an arrow key (or its rebound key) points, or null for other keys. */
    static GraphNavigation.@Nullable Direction direction(KeyEvent event) {
        if (BookKeys.NAVIGATE_UP.matches(event)) {
            return GraphNavigation.Direction.UP;
        }
        if (BookKeys.NAVIGATE_DOWN.matches(event)) {
            return GraphNavigation.Direction.DOWN;
        }
        if (BookKeys.NAVIGATE_LEFT.matches(event)) {
            return GraphNavigation.Direction.LEFT;
        }
        if (BookKeys.NAVIGATE_RIGHT.matches(event)) {
            return GraphNavigation.Direction.RIGHT;
        }
        return null;
    }

    /** Whether typed characters go to the focused widget: not right after the search key that focused the search box. */
    boolean acceptsText() {
        return !ignoreTextInput;
    }

    void keyReleased() {
        ignoreTextInput = false;
    }

    /** Handles a pressed key; returns false for keys the book does not use. */
    boolean keyPressed(KeyEvent event) {
        ignoreTextInput = false;
        if (QuestlineCompleteCard.current() != null && (event.isEscape() || BookKeys.OPEN.matches(event))) {
            QuestlineCompleteCard.dismiss();
            return true;
        }
        if (search.isFocused()) {
            if (event.key() == InputConstants.KEY_TAB) {
                search.unfocus();
                moveFocus(!event.hasShiftDown());
            } else {
                search.keyPressed(event, questId -> selection.focus(questId, true));
            }
            return true;
        }
        if (themeMenu.isOpen() && themeMenu.keyPressed(event)) {
            return true;
        }
        if (event.key() == InputConstants.KEY_TAB) {
            moveFocus(!event.hasShiftDown());
            return true;
        }
        if (BookKeys.OPEN.matches(event)) {
            activate();
            return true;
        }
        if (event.isEscape() && escape()) {
            return true;
        }
        return shortcut(event);
    }

    /** Enter: presses the focused control, opens the quest the arrow keys moved to, or reads the selected quest. */
    private void activate() {
        Identifier keyed = quest;
        Identifier selected = selection.selected();
        if (ui.hasFocus()) {
            ui.activateFocused();
        } else if (keyed != null && ClientQuestData.quest(keyed) != null) {
            QuestView view = ClientQuestData.quest(keyed);
            selection.openQuest(keyed);
            narrate.accept(BookNarration.details(view));
        } else if (selected != null && ClientQuestData.quest(selected) != null) {
            narrate.accept(BookNarration.details(ClientQuestData.quest(selected)));
        }
    }

    /** Escape: closes the detail panel, then drops the keyboard focus; returns false when there was neither. */
    private boolean escape() {
        if (selection.selected() != null) {
            selection.deselect();
            return true;
        }
        if (ui.hasFocus() || quest != null) {
            ui.clearFocus();
            quest = null;
            return true;
        }
        return false;
    }

    /** The book's other keys, checked in this order; Alt+arrows come before the plain arrows, which use the same keys. */
    private boolean shortcut(KeyEvent event) {
        if (BookKeys.HISTORY_BACK.matches(event)) {
            selection.goBack();
            return true;
        }
        if (BookKeys.HISTORY_FORWARD.matches(event)) {
            selection.goForward();
            return true;
        }
        GraphNavigation.Direction direction = direction(event);
        if (direction != null) {
            navigate(direction);
            return true;
        }
        if (BookKeys.SEARCH.matches(event)) {
            ignoreTextInput = true;
            search.focus();
            return true;
        }
        if (BookKeys.FIT.matches(event)) {
            if (!BookSession.listView) {
                canvas.fitToScreen();
            }
            return true;
        }
        if (BookKeys.HOME.matches(event)) {
            toggleHome();
            return true;
        }
        if (BookKeys.LIST_VIEW.matches(event)) {
            BookSession.home = false;
            toggleListView.run();
            return true;
        }
        if (BookKeys.MINIMAP.matches(event) && !BookSession.listView) {
            CanvasToolbar.toggleMinimap();
            return true;
        }
        if (BookKeys.NEXT_QUEST.matches(event)) {
            jumpToNext();
            return true;
        }
        if (BookKeys.RECIPES.matches(event) && showRecipes.getAsBoolean()) {
            return true;
        }
        if (BookKeys.THEMES.matches(event)) {
            themeMenu.toggle(true);
            return true;
        }
        if (QuestlinesClient.OPEN_BOOK.matches(event)) {
            close.run();
            return true;
        }
        return false;
    }

    private void toggleHome() {
        if (BookSession.home) {
            BookSession.home = false;
        } else {
            selection.showHome();
        }
        quest = null;
        ui.clearFocus();
    }

    private void jumpToNext() {
        selection.jumpToNext();
        Identifier selected = selection.selected();
        if (selected != null) {
            QuestView view = ClientQuestData.quest(selected);
            if (view != null) {
                narrate.accept(BookNarration.node(view));
            }
        }
    }

    /** Tab and Shift+Tab: moves through the buttons, entries and chips of the book. */
    void moveFocus(boolean forward) {
        quest = null;
        Component label = ui.moveFocus(forward);
        if (label != null) {
            narrate.accept(label);
        }
    }

    /** Arrow keys, starting from the quest moved to before or else the selected quest. */
    private void navigate(GraphNavigation.Direction direction) {
        boolean forward = direction == GraphNavigation.Direction.DOWN || direction == GraphNavigation.Direction.RIGHT;
        if (ui.hasFocus() || BookSession.home || ClientQuestData.questlines().isEmpty()) {
            moveFocus(forward);
            return;
        }
        Identifier from = quest != null ? quest : selection.selected();
        Identifier next;
        if (BookSession.listView) {
            next = nextInList(from, forward);
            list.reveal = next;
        } else {
            QuestView fromQuest = from == null ? null : ClientQuestData.quest(from);
            if (fromQuest == null || !fromQuest.questline().equals(canvas.questline())) {
                // First press: start at the selected quest or the one nearest the middle of the view.
                next = GraphNavigation.nearest(canvas.navigationNodes(), canvas.viewCenterX(), canvas.viewCenterY());
            } else {
                next = GraphNavigation.step(canvas.navigationNodes(), canvas.links(), from, direction);
                if (next == null) {
                    narrate.accept(Component.translatable("questlines.narration.no_quest_that_way"));
                    return;
                }
            }
        }
        if (next != null) {
            moveTo(next);
        }
    }

    /** The quest after (or before) {@code from} in the list view's order, wrapping around. */
    private @Nullable Identifier nextInList(@Nullable Identifier from, boolean forward) {
        List<Identifier> order = new ArrayList<>();
        for (QuestListView.Section section : QuestBookScreen.listSections(canvas, search.filter())) {
            for (QuestView listed : section.quests()) {
                order.add(listed.id());
            }
        }
        return GraphNavigation.cycle(order, from != null && order.contains(from) ? from : null, forward);
    }

    private void moveTo(Identifier next) {
        quest = next;
        QuestView view = ClientQuestData.quest(next);
        if (view != null) {
            if (!BookSession.listView) {
                canvas.ensureVisible(view);
            }
            NewMarkers.markSeen(view);
            narrate.accept(BookNarration.node(view));
        }
    }
}
