package com.daqem.questlines.client.gui.book;

import com.daqem.questlines.client.gui.theme.ThemeColor;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** The thumb maths shared by the paper columns, the sidebar and the editor inspector. */
class ScrollbarTest {

    @Test
    void theThumbShowsTheVisibleShareAndIsAtLeastTwelvePixels() {
        assertEquals(50, Scrollbar.thumbLength(100, 200));
        assertEquals(12, Scrollbar.thumbLength(100, 5000));
    }

    @Test
    void theThumbRunsFromTheTopToTheEndOfItsRange() {
        assertEquals(10, Scrollbar.thumbTop(10, 100, 200, 0));
        assertEquals(35, Scrollbar.thumbTop(10, 100, 200, 50));
        assertEquals(60, Scrollbar.thumbTop(10, 100, 200, 100), "the thumb ends at top + view");
    }

    @Test
    void theEditorInspectorHasAThumbButNoTrack() {
        assertNull(Scrollbar.EDITOR.track());
        assertEquals(ThemeColor.EDITOR_SCROLL_THUMB, Scrollbar.EDITOR.thumb());
        assertEquals(0x80FFFFFF, ThemeColor.EDITOR_SCROLL_THUMB.defaultValue);
        assertEquals("editor.scroll_thumb", ThemeColor.EDITOR_SCROLL_THUMB.key);
    }
}
