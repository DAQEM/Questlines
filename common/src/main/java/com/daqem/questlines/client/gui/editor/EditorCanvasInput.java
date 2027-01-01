package com.daqem.questlines.client.gui.editor;

import com.daqem.questlines.client.gui.GuiUtil;
import com.daqem.questlines.client.gui.Theme;
import com.daqem.questlines.client.gui.book.QuestCanvas;
import com.daqem.questlines.client.gui.theme.ThemeColor;
import com.daqem.questlines.network.view.QuestView;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Mouse handling on the editor canvas. Click selects, Shift-click toggles, drag moves (snapping to half cells unless
 * Shift is held), Alt-drag duplicates, Ctrl-drag from a quest links it to (or unlinks it from) another quest or creates
 * a new dependent quest on empty space, drag on empty space box-selects, right or middle drag pans, double-click
 * creates a quest and right-click opens the context menu. Also draws what a drag in progress will do.
 */
final class EditorCanvasInput {

    /** Drags shorter than this, in pixels, count as clicks. */
    private static final double CLICK_DISTANCE = 3;

    private enum Drag { NONE, PAN, MOVE, BOX, LINK }

    private final EditorScreen screen;
    private final EditorActions actions;
    private final EditorContextMenu menu;
    private Drag drag = Drag.NONE;
    private double pressX;
    private double pressY;
    private double dragDistance;
    private @Nullable Identifier pressed;
    private int pressButton;
    private boolean snap = true;

    EditorCanvasInput(EditorScreen screen, EditorActions actions, EditorContextMenu menu) {
        this.screen = screen;
        this.actions = actions;
        this.menu = menu;
    }

    /** Whether a drag is in progress. */
    boolean dragging() {
        return drag != Drag.NONE;
    }

    /** Whether quests are being dragged to a new place. */
    boolean moving() {
        return drag == Drag.MOVE;
    }

    // ------------------------------------------------------------------ mouse

    /** Starts a click or drag on the canvas. */
    void press(MouseButtonEvent event, boolean doubleClick) {
        pressX = event.x();
        pressY = event.y();
        dragDistance = 0;
        pressButton = event.button();
        QuestView quest = screen.canvas.questAt(event.x(), event.y());
        pressed = quest == null ? null : quest.id();
        if (event.isMiddleMouse() || event.isRightMouse() || (event.isLeftMouse() && event.hasAltDown() && quest == null)) {
            drag = Drag.PAN;
        } else if (event.isLeftMouse()) {
            drag = quest == null ? pressEmpty(event, doubleClick) : pressQuest(event, quest.id());
        }
    }

    private Drag pressEmpty(MouseButtonEvent event, boolean doubleClick) {
        if (doubleClick) {
            actions.createAt(event.x(), event.y(), null);
            return Drag.NONE;
        }
        if (!event.hasShiftDown()) {
            screen.navigation.clearSelection();
        }
        return Drag.BOX;
    }

    private Drag pressQuest(MouseButtonEvent event, Identifier quest) {
        if (event.hasControlDown()) {
            return Drag.LINK;
        }
        if (event.hasShiftDown()) {
            screen.navigation.select(quest, true);
            return Drag.NONE;
        }
        if (!screen.navigation.selection().contains(quest)) {
            screen.navigation.select(quest, false);
        }
        if (event.hasAltDown()) {
            actions.duplicateSelection(0, 0);
        }
        return Drag.MOVE;
    }

    void drag(MouseButtonEvent event, double dx, double dy) {
        dragDistance += Math.abs(dx) + Math.abs(dy);
        snap = !event.hasShiftDown();
        if (drag == Drag.PAN) {
            screen.canvas.pan(dx, dy);
        }
    }

    /** Ends the drag started by the same button; returns false when there is none. */
    boolean release(MouseButtonEvent event) {
        if (drag == Drag.NONE || event.button() != pressButton) {
            return false;
        }
        Drag finished = drag;
        drag = Drag.NONE;
        switch (finished) {
            case PAN -> finishPan(event);
            case MOVE -> finishMove(event);
            case BOX -> finishBox(event);
            case LINK -> finishLink(event);
            default -> {
            }
        }
        pressed = null;
        return true;
    }

    private boolean clicked() {
        return dragDistance < CLICK_DISTANCE;
    }

    /** A right click without dragging opens the context menu. */
    private void finishPan(MouseButtonEvent event) {
        if (event.isRightMouse() && clicked()) {
            menu.open(event.x(), event.y());
        }
    }

    /** Commits the move; a plain click on a quest of a larger selection selects just that quest. */
    private void finishMove(MouseButtonEvent event) {
        if (!clicked() && !actions.guard(screen.navigation.selection())) {
            actions.moveSelection(gridDistance(event.x() - pressX), gridDistance(event.y() - pressY), !event.hasShiftDown());
        } else if (pressed != null && screen.navigation.selection().size() > 1) {
            screen.navigation.select(pressed, false);
        }
        screen.navigation.invalidateViews();
    }

    private void finishBox(MouseButtonEvent event) {
        if (!clicked()) {
            int bx0 = (int) Math.min(pressX, event.x());
            int by0 = (int) Math.min(pressY, event.y());
            int bx1 = (int) Math.max(pressX, event.x());
            int by1 = (int) Math.max(pressY, event.y());
            QuestCanvas canvas = screen.canvas;
            List<Identifier> boxed = new ArrayList<>();
            for (QuestView view : screen.navigation.views()) {
                double sx = canvas.screenX(view.x() * QuestCanvas.GRID);
                double sy = canvas.screenY(view.y() * QuestCanvas.GRID);
                if (sx >= bx0 && sx <= bx1 && sy >= by0 && sy <= by1) {
                    boxed.add(view.id());
                }
            }
            screen.navigation.addToSelection(boxed);
        } else {
            screen.rebuild();
        }
    }

    /** Links to the quest under the mouse, or creates a quest requiring the pressed one on empty canvas. */
    private void finishLink(MouseButtonEvent event) {
        if (pressed == null || clicked()) {
            return;
        }
        QuestView target = screen.canvas.questAt(event.x(), event.y());
        if (target == null) {
            if (screen.canvas.contains(event.x(), event.y())) {
                actions.createAt(event.x(), event.y(), pressed);
            }
        } else if (!target.id().equals(pressed)) {
            actions.toggleLink(pressed, target.id());
        }
    }

    /** A distance dragged on screen, in grid cells. */
    private double gridDistance(double pixels) {
        return pixels / screen.canvas.zoom() / QuestCanvas.GRID;
    }

    // ------------------------------------------------------------------ feedback

    /** Shows the selected quests where the move in progress would put them. */
    void previewMove() {
        double dx = gridDistance(screen.ui.mouseX - pressX);
        double dy = gridDistance(screen.ui.mouseY - pressY);
        List<QuestView> views = screen.navigation.views();
        List<QuestView> moved = new ArrayList<>(views.size());
        for (QuestView view : views) {
            moved.add(screen.navigation.selection().contains(view.id()) ? moved(view, dx, dy) : view);
        }
        screen.canvas.preview(moved, screen.navigation.selection());
    }

    private QuestView moved(QuestView view, double dx, double dy) {
        double x = view.x() + dx;
        double y = view.y() + dy;
        if (snap) {
            x = Math.round(x * 2) / 2.0;
            y = Math.round(y * 2) / 2.0;
        }
        return view.withPosition((float) x, (float) y);
    }

    /** The selection box, or the arrow of a link being drawn. */
    void renderDrag(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        if (drag == Drag.BOX) {
            int bx0 = (int) Math.min(pressX, mouseX);
            int by0 = (int) Math.min(pressY, mouseY);
            int bx1 = (int) Math.max(pressX, mouseX);
            int by1 = (int) Math.max(pressY, mouseY);
            graphics.fill(bx0, by0, bx1, by1, Theme.color(ThemeColor.EDITOR_SELECTION, 0x30));
            graphics.outline(bx0, by0, bx1 - bx0, by1 - by0, Theme.color(ThemeColor.EDITOR_SELECTION));
        } else if (drag == Drag.LINK && pressed != null) {
            QuestView from = screen.navigation.views().stream().filter(v -> v.id().equals(pressed)).findFirst().orElse(null);
            if (from != null) {
                float sx = (float) screen.canvas.screenX(from.x() * QuestCanvas.GRID);
                float sy = (float) screen.canvas.screenY(from.y() * QuestCanvas.GRID);
                GuiUtil.line(graphics, sx, sy, mouseX, mouseY, 2, Theme.color(ThemeColor.EDGE_HIGHLIGHT));
                GuiUtil.arrowHead(graphics, sx, sy, mouseX, mouseY, 5, Theme.color(ThemeColor.EDGE_HIGHLIGHT));
            }
        }
    }

    /** A hand over a quest when idle, a move cursor while panning. */
    void requestCursor(GuiGraphicsExtractor graphics) {
        if (screen.canvas.hovered() != null && drag == Drag.NONE) {
            graphics.requestCursor(CursorTypes.POINTING_HAND);
        } else if (drag == Drag.PAN) {
            graphics.requestCursor(CursorTypes.RESIZE_ALL);
        }
    }
}
