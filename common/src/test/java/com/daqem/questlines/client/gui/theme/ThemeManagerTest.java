package com.daqem.questlines.client.gui.theme;

import com.daqem.questlines.book.Appearance;
import com.daqem.questlines.client.data.ClientQuestData;
import com.daqem.questlines.network.view.BookView;
import com.daqem.questlines.network.view.QuestlineView;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The canvas background lookup of {@link ThemeManager}; picking a theme reads the client config and is covered by ThemeSelectionTest. */
class ThemeManagerTest {

    private static final Appearance.CanvasBackground BOOK = new Appearance.CanvasBackground(id("book"), Appearance.CanvasBackground.Mode.TILE, 64, true);
    private static final Appearance.CanvasBackground OWN = new Appearance.CanvasBackground(id("own"), Appearance.CanvasBackground.Mode.STRETCH, 32, false);

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("test", path);
    }

    private static QuestlineView line(String path, Appearance appearance) {
        return new QuestlineView(id(path), Component.literal(path), List.of(), Optional.empty(), 0, Optional.empty(), Optional.empty(), appearance, false);
    }

    private static void load(Appearance book, QuestlineView... lines) {
        ClientQuestData.setBook(new BookView(Optional.empty(), List.of(), List.of(lines), List.of(), List.of(), List.of(), book));
    }

    @AfterEach
    void clear() {
        ClientQuestData.clear();
    }

    @Test
    void aQuestlineBackgroundWinsOverTheBooks() {
        load(new Appearance(Optional.empty(), List.of(), Optional.of(BOOK)),
                line("styled", new Appearance(Optional.empty(), List.of(), Optional.of(OWN))), line("plain", Appearance.NONE));
        assertEquals(Optional.of(OWN), ThemeManager.background(id("styled")));
        assertEquals(Optional.of(BOOK), ThemeManager.background(id("plain")));
        assertEquals(Optional.of(BOOK), ThemeManager.background(id("unknown")));
        assertEquals(Optional.of(BOOK), ThemeManager.background(null), "the home page uses the book's background");
    }

    @Test
    void noBackgroundAnywhereIsEmpty() {
        load(Appearance.NONE, line("plain", Appearance.NONE));
        assertEquals(Optional.empty(), ThemeManager.background(id("plain")));
        assertEquals(Optional.empty(), ThemeManager.background(null));
    }
}
