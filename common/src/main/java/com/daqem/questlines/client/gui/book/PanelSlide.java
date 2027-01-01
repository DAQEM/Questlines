package com.daqem.questlines.client.gui.book;

import com.daqem.questlines.client.data.ClientQuestData;
import com.daqem.questlines.network.view.QuestView;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import org.jetbrains.annotations.Nullable;

/**
 * The detail panel sliding in from the right edge of the canvas while a quest is selected, and out again after it is
 * deselected, easing out over about a sixth of a second. While closing it keeps showing the last selected quest.
 */
final class PanelSlide {

    private final QuestCanvas canvas;
    private final QuestDetailPanel panel;
    private final BookFrame frame;
    private float slide;
    private long lastFrame;
    /** Quest shown in the detail panel; stays set while the panel slides closed. */
    private @Nullable Identifier quest;

    PanelSlide(QuestCanvas canvas, QuestDetailPanel panel, BookFrame frame) {
        this.canvas = canvas;
        this.panel = panel;
        this.frame = frame;
    }

    /** Closes the panel at once, for example when another questline opens. */
    void reset() {
        slide = 0;
    }

    /** Whether any of the panel is on screen. */
    boolean shown() {
        return slide > 0.01F;
    }

    /** Moves the panel a frame's step towards open or closed, and widens the visible canvas when nothing is selected. */
    void animate(@Nullable Identifier selected) {
        animate(selected, Util.getMillis());
    }

    /** {@link #animate(Identifier)} for a frame drawn at {@code now}, in milliseconds. */
    void animate(@Nullable Identifier selected, long now) {
        float delta = lastFrame == 0 ? 0 : Math.min(0.1F, (now - lastFrame) / 1000.0F);
        lastFrame = now;
        float target = selected != null ? 1.0F : 0.0F;
        if (slide != target) {
            float step = delta * 6.0F;
            slide = target > slide ? Math.min(target, slide + step) : Math.max(target, slide - step);
        }
        if (selected == null) {
            canvas.visibleX1 = canvas.x1;
        }
        updateBounds();
    }

    /** Places the panel at the right edge of the canvas, pushed out by the part of the slide still to go. */
    void updateBounds() {
        int panelX1 = canvas.x1;
        int offset = Math.round((1.0F - easeOut(slide)) * (frame.panelWidth + 4));
        panel.setBounds(panelX1 - frame.panelWidth + offset, canvas.y0, panelX1 + offset, canvas.y1, canvas.x1);
    }

    private static float easeOut(float t) {
        return 1.0F - (1.0F - t) * (1.0F - t);
    }

    /** The quest the panel shows this frame, following the selection; null while the panel is closed. */
    @Nullable QuestView visibleQuest(@Nullable Identifier selected) {
        if (selected != null) {
            quest = selected;
        }
        QuestView view = quest == null ? null : ClientQuestData.quest(quest);
        return view != null && shown() ? view : null;
    }
}
