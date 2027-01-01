package com.daqem.questlines.client.gui.book;

import com.daqem.questlines.client.gui.theme.ThemeDefinition;
import com.daqem.questlines.client.gui.theme.ThemeParser;
import com.daqem.questlines.client.gui.theme.ThemeResolver;
import com.google.gson.JsonParser;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BookFrameTest {

    private final BookFrame frame = new BookFrame();
    /** The canvas only needs a font to draw; layout never touches it. */
    private final QuestCanvas canvas = new QuestCanvas(null);

    private static ThemeDefinition theme(String name, String json) {
        Identifier id = Identifier.fromNamespaceAndPath("test", name);
        Map<Identifier, ThemeDefinition> themes = ThemeResolver.resolve(
                Map.of(id, ThemeParser.parse(id, JsonParser.parseString(json).getAsJsonObject())), sprite -> false, (theme, message) -> {
                });
        return themes.get(id);
    }

    @Test
    void largeWindowsGetTheCentredMaximumFrame() {
        frame.place(800, 500, canvas);
        assertEquals(100, frame.left);
        assertEquals(70, frame.top);
        assertEquals(700, frame.right);
        assertEquals(430, frame.bottom);

        // Sidebar below the 7 px border and 18 px title band, a quarter of the width capped at 132.
        assertEquals(107, frame.sideX0);
        assertEquals(95, frame.sideY0);
        assertEquals(239, frame.sideX1);
        assertEquals(423, frame.sideY1);

        // Canvas fills the rest, 3 px right of the sidebar.
        assertEquals(242, canvas.x0);
        assertEquals(95, canvas.y0);
        assertEquals(693, canvas.x1);
        assertEquals(423, canvas.y1);
        assertEquals(693, canvas.visibleX1);
        assertEquals(184, frame.panelWidth);
    }

    @Test
    void smallWindowsKeepASixPixelMarginAndTheMinimumSidebar() {
        frame.place(300, 200, canvas);
        assertEquals(6, frame.left);
        assertEquals(6, frame.top);
        assertEquals(294, frame.right);
        assertEquals(194, frame.bottom);
        assertEquals(100, frame.sideX1 - frame.sideX0);
        assertEquals(116, canvas.x0);
        assertEquals(287, canvas.x1);
        // The panel takes 11/20 of a narrow canvas.
        assertEquals(94, frame.panelWidth);
    }

    @Test
    void anOpenDetailPanelStaysOpenWhenTheWindowResizes() {
        frame.place(800, 500, canvas);
        canvas.visibleX1 = canvas.x1 - frame.panelWidth;

        frame.place(1000, 600, canvas);
        assertEquals(793, canvas.x1);
        assertEquals(793 - 184, canvas.visibleX1);
    }

    @Test
    void aClosedPanelLeavesTheWholeCanvasVisible() {
        frame.place(800, 500, canvas);
        frame.place(1000, 600, canvas);
        assertEquals(canvas.x1, canvas.visibleX1);
    }

    @Test
    void takesTheFrameMetricsOfTheTheme() {
        ThemeDefinition compact = theme("compact", "{\"metrics\": {\"border\": 3, \"header\": 12}}");
        ThemeDefinition sameSize = theme("same", "{\"metrics\": {\"border\": 3, \"header\": 12}}");

        assertFalse(frame.madeFor(ThemeDefinition.DEFAULTS));
        assertFalse(frame.applyTheme(ThemeDefinition.DEFAULTS), "the defaults are the starting metrics");
        assertTrue(frame.madeFor(ThemeDefinition.DEFAULTS));

        assertTrue(frame.applyTheme(compact));
        assertTrue(frame.madeFor(compact));
        assertFalse(frame.madeFor(ThemeDefinition.DEFAULTS));
        assertEquals(3, frame.border);
        assertEquals(12, frame.header);
        assertFalse(frame.applyTheme(sameSize), "another theme with the same metrics needs no new layout");
        assertTrue(frame.madeFor(sameSize));

        frame.place(800, 500, canvas);
        assertEquals(70 + 3 + 12, frame.sideY0);
        assertEquals(103, frame.sideX0);
        assertEquals(697, canvas.x1);
    }
}
