package com.daqem.questlines.book.parse;

import com.daqem.questlines.book.Appearance;
import com.daqem.questlines.book.BookProblem;
import com.daqem.questlines.book.QuestBook;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Book and questline themes and backgrounds; see {@link AppearanceParser}. */
class AppearanceParserTest extends BookParseTestBase {

    @Test
    void readsBookAndQuestlineAppearance() {
        file("book", "{\"title\": \"Pack\", \"theme\": \"dark\", \"themes\": [\"dark\", \"pack:space\"], \"background\": \"gui/stars\"}");
        file("line/_questline", "{\"theme\": \"pack:space\", \"background\": {\"texture\": \"other:textures/gui/sea.png\", \"mode\": \"stretch\", \"size\": 32, \"grid\": true}}");
        file("line/a", "{}");
        file("plain/b", "{}");
        QuestBook book = parse();
        assertTrue(errors(book).isEmpty(), () -> "unexpected errors " + book.problems());

        Appearance bookLook = book.appearance();
        assertEquals(Optional.of(Identifier.fromNamespaceAndPath("questlines", "dark")), bookLook.theme());
        assertEquals(List.of(Identifier.fromNamespaceAndPath("questlines", "dark"), id("space")), bookLook.themes());
        Appearance.CanvasBackground stars = bookLook.background().orElseThrow();
        assertEquals(id("textures/gui/stars.png"), stars.texture());
        assertEquals(Appearance.CanvasBackground.Mode.TILE, stars.mode());
        assertEquals(Appearance.CanvasBackground.DEFAULT_SIZE, stars.size());
        assertFalse(stars.grid());

        Appearance lineLook = book.questline(id("line")).appearance();
        assertEquals(Optional.of(id("space")), lineLook.theme());
        assertTrue(lineLook.themes().isEmpty());
        Appearance.CanvasBackground sea = lineLook.background().orElseThrow();
        assertEquals(Identifier.fromNamespaceAndPath("other", "textures/gui/sea.png"), sea.texture());
        assertEquals(Appearance.CanvasBackground.Mode.STRETCH, sea.mode());
        assertEquals(32, sea.size());
        assertTrue(sea.grid());
        assertEquals(Appearance.NONE, book.questline(id("plain")).appearance());
    }

    @Test
    void badAppearanceIsAFieldError() {
        file("line/_questline", "{\"background\": {\"texture\": \"x\", \"mode\": \"wobble\"}}");
        file("other/_questline", "{\"background\": {\"texture\": \"x\", \"size\": 2}}");
        file("line/a", "{}");
        file("other/b", "{}");
        QuestBook book = parse();
        List<BookProblem> errors = errors(book);
        assertEquals(2, errors.size(), book.problems()::toString);
        assertEquals(List.of("background.mode", "background"), errors.stream().map(BookProblem::field).toList(), errors::toString);
    }
}
