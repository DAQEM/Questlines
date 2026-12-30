package com.daqem.questlines.client.gui.book;

import com.daqem.questlines.client.data.ClientQuestData;
import com.daqem.questlines.network.view.QuestView;
import net.minecraft.client.input.MouseButtonEvent;

import java.util.function.Consumer;

/**
 * A mouse press on the canvas and what it turns into: dragging more than 3 pixels pans the graph, dragging on the
 * minimap moves the view there, a left click without dragging picks the quest under the cursor or deselects, and a
 * right click picks the quest and centers the view on it.
 */
final class CanvasMouse {

    private final QuestCanvas canvas;
    private boolean pressed;
    private boolean draggingMinimap;
    private boolean panning;
    private double distance;

    CanvasMouse(QuestCanvas canvas) {
        this.canvas = canvas;
    }

    /** Whether the view is being panned, during which the graph shows no hover. */
    boolean panning() {
        return panning;
    }

    /**
     * A press on the canvas outside the detail panel. On the home page and in the list view it is only taken; in the
     * graph a left press on the minimap starts seeking, a left or middle press starts a click or a pan, and a right
     * click on a quest calls {@code pickAndCenter}. Returns whether the press was taken.
     */
    boolean press(MouseButtonEvent event, boolean overPanel, Consumer<QuestView> pickAndCenter) {
        double x = event.x();
        double y = event.y();
        if ((BookSession.listView || BookSession.home) && !overPanel && canvas.contains(x, y)) {
            return true;
        }
        if (!overPanel && event.isLeftMouse() && canvas.minimapContains(x, y)) {
            draggingMinimap = true;
            canvas.seekMinimap(x, y);
            return true;
        }
        if (overPanel || !canvas.contains(x, y) || ClientQuestData.questlines().isEmpty()) {
            return false;
        }
        if (event.isLeftMouse() || event.isMiddleMouse()) {
            pressed = true;
            panning = false;
            distance = 0;
            return true;
        }
        if (event.isRightMouse()) {
            QuestView quest = canvas.questAt(x, y);
            if (quest != null) {
                pickAndCenter.accept(quest);
                return true;
            }
        }
        return false;
    }

    /** Returns whether the drag belongs to a press on the graph or the minimap. */
    boolean drag(double x, double y, double dx, double dy) {
        if (draggingMinimap) {
            canvas.seekMinimap(x, y);
            return true;
        }
        if (!pressed) {
            return false;
        }
        distance += Math.abs(dx) + Math.abs(dy);
        if (distance > 3) {
            panning = true;
        }
        if (panning) {
            canvas.pan(dx, dy);
        }
        return true;
    }

    /**
     * Ends the press. A left click that did not pan picks the quest under the cursor, or calls {@code miss} when there
     * is none. Returns whether the release belongs to a press on the graph or the minimap.
     */
    boolean release(MouseButtonEvent event, Consumer<QuestView> pick, Runnable miss) {
        if (draggingMinimap) {
            draggingMinimap = false;
            return true;
        }
        if (!pressed) {
            return false;
        }
        pressed = false;
        if (!panning && event.isLeftMouse()) {
            QuestView quest = canvas.questAt(event.x(), event.y());
            if (quest != null) {
                pick.accept(quest);
            } else {
                miss.run();
            }
        }
        panning = false;
        return true;
    }
}
