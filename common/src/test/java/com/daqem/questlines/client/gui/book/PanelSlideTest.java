package com.daqem.questlines.client.gui.book;

import com.daqem.questlines.client.data.ClientQuestData;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.network.view.QuestlineView;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Frames are given explicit times; the slide moves 6 per second and a frame's step is capped at 0.6. */
class PanelSlideTest {

    private static final int PANEL_WIDTH = 184;

    private final QuestlineView line = BookFixtures.line("line", 0);
    private final QuestView quest = BookFixtures.quest("quest", line.id(), 0, 0);
    /** Canvas and panel only need fonts and the UI helper to draw; placing them does not. */
    private final QuestCanvas canvas = new QuestCanvas(null);
    private final QuestDetailPanel panel = new QuestDetailPanel(null, id -> {
    }, id -> {
    }, () -> {
    }, new QuestDetailPanel.History(() -> false, () -> false, () -> {
    }, () -> {
    }));
    private PanelSlide slide;
    /** Time of the last frame, in milliseconds. */
    private long now = 1000;

    @BeforeEach
    void setUp() {
        BookFixtures.setBook(List.of(line), List.of(quest), List.of());
        canvas.setBounds(100, 50, 600, 350);
        BookFrame frame = new BookFrame();
        frame.panelWidth = PANEL_WIDTH;
        slide = new PanelSlide(canvas, panel, frame);
    }

    @AfterEach
    void clear() {
        ClientQuestData.clear();
    }

    /** Runs one animation frame some milliseconds after the previous one. */
    private void frame(long afterMillis, Object selected) {
        now += afterMillis;
        slide.animate(selected == null ? null : quest.id(), now);
    }

    @Test
    void closedPanelSitsJustPastTheCanvasEdge() {
        assertFalse(slide.shown());
        slide.updateBounds();
        assertEquals(600 + 4, panel.x0);
        assertEquals(600 + PANEL_WIDTH + 4, panel.x1);
        assertEquals(50, panel.y0);
        assertEquals(350, panel.y1);
        assertNull(slide.visibleQuest(quest.id()), "nothing is shown before the panel slides in");
    }

    @Test
    void slidesInOverAFewFramesAndShowsTheSelectedQuest() {
        frame(0, quest);
        assertFalse(slide.shown(), "the first frame has no elapsed time to move by");

        frame(30, quest);
        assertTrue(slide.shown());
        // 30 ms moves the slide to 0.18, eased to 0.3276: the panel still sticks out 126 of its 188 pixels.
        assertEquals(600 - PANEL_WIDTH + 126, panel.x0, "part way in");
        assertSame(quest, slide.visibleQuest(quest.id()));

        frame(150, quest);
        frame(150, quest);
        assertEquals(600 - PANEL_WIDTH, panel.x0, "fully open against the right edge");
        assertEquals(600, panel.x1);
    }

    @Test
    void keepsShowingTheLastQuestWhileSlidingOut() {
        frame(0, quest);
        frame(150, quest);
        frame(150, quest);
        // The screen asks for the quest to draw every frame.
        assertSame(quest, slide.visibleQuest(quest.id()));
        canvas.visibleX1 = canvas.x1 - PANEL_WIDTH;

        frame(120, null);
        assertEquals(600, canvas.visibleX1, "the canvas widens as soon as nothing is selected");
        assertTrue(slide.shown());
        assertSame(quest, slide.visibleQuest(null), "the closing panel keeps the last quest");

        frame(150, null);
        frame(150, null);
        assertFalse(slide.shown());
        assertNull(slide.visibleQuest(null));
        assertEquals(600 + 4, panel.x0);
    }

    @Test
    void resetClosesAtOnce() {
        frame(0, quest);
        frame(150, quest);
        assertTrue(slide.shown());
        slide.reset();
        assertFalse(slide.shown());
        assertNull(slide.visibleQuest(quest.id()));
    }

    @Test
    void aQuestThatLeftTheBookIsNotShown() {
        frame(0, quest);
        frame(150, quest);
        ClientQuestData.clear();
        assertNull(slide.visibleQuest(quest.id()));
    }
}
