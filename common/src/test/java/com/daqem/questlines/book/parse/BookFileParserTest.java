package com.daqem.questlines.book.parse;

import com.daqem.questlines.book.Appearance;
import com.daqem.questlines.book.BookProblem;
import com.daqem.questlines.book.Category;
import com.daqem.questlines.book.ClaimMode;
import com.daqem.questlines.book.QuestDefaults;
import com.daqem.questlines.book.ProgressScope;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** {@link BookFileParser} and the {@link Category} records it builds. */
class BookFileParserTest {

    private final List<BookProblem> problems = new ArrayList<>();
    private final BookFileParser parser = new BookFileParser(JsonOps.INSTANCE, key -> false, problems);

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    private static Identifier id(String ns) {
        return Identifier.fromNamespaceAndPath(ns, "book");
    }

    @Test
    void nothingReadMeansBuiltInValues() {
        assertNull(parser.title());
        assertEquals(Appearance.NONE, parser.appearance());
        assertTrue(parser.categories().isEmpty());
        assertEquals(QuestDefaults.DEFAULT, parser.defaults("any"));
    }

    @Test
    void readsTitleAppearanceAndDefaultsPerNamespace() {
        parser.read(id("a"), json("{ \"title\": \"Adventures\", \"theme\": \"parchment\", \"defaults\": { \"claim\": \"auto\" } }"));
        parser.read(id("b"), json("{ \"defaults\": { \"scope\": \"team\" } }"));
        assertEquals("Adventures", parser.title().getString());
        assertEquals(Identifier.fromNamespaceAndPath("questlines", "parchment"), parser.appearance().theme().orElseThrow());
        assertEquals(ClaimMode.AUTO, parser.defaults("a").claim());
        assertEquals(ProgressScope.PLAYER, parser.defaults("a").scope());
        assertEquals(ProgressScope.TEAM, parser.defaults("b").scope());
        assertEquals(QuestDefaults.DEFAULT, parser.defaults("c"));
        assertTrue(problems.isEmpty());
    }

    @Test
    void laterFilesOverrideTitleAndAppearanceOnlyWhenTheySetThem() {
        parser.read(id("a"), json("{ \"title\": \"First\", \"theme\": \"parchment\" }"));
        parser.read(id("b"), json("{ }"));
        assertEquals("First", parser.title().getString());
        assertTrue(parser.appearance().theme().isPresent());
        parser.read(id("c"), json("{ \"title\": \"Second\", \"theme\": \"mod:dark\" }"));
        assertEquals("Second", parser.title().getString());
        assertEquals(Identifier.fromNamespaceAndPath("mod", "dark"), parser.appearance().theme().orElseThrow());
    }

    @Test
    void categoriesKeepFileOrderAndDefaultTheirOrderToTheirIndex() {
        parser.read(id("pack"), json("""
                { "categories": [
                  { "id": "main", "title": "Main Story" },
                  { "id": "other:side", "order": 7, "collapsed": true },
                  { "id": "extras" }
                ] }"""));
        List<Category> categories = List.copyOf(parser.categories().values());
        assertEquals(3, categories.size());

        Category main = categories.get(0);
        assertEquals(Identifier.fromNamespaceAndPath("pack", "main"), main.id());
        assertEquals("Main Story", main.title().getString());
        assertEquals(0, main.order());
        assertFalse(main.collapsedByDefault());

        Category side = categories.get(1);
        assertEquals(Identifier.fromNamespaceAndPath("other", "side"), side.id());
        assertEquals(7, side.order());
        assertTrue(side.collapsedByDefault());

        Category extras = categories.get(2);
        assertEquals(2, extras.order());
        Component title = extras.title();
        TranslatableContents contents = assertInstanceOf(TranslatableContents.class, title.getContents());
        assertEquals("category.pack.extras.title", contents.getKey());
        assertEquals("Extras", contents.getFallback(), "an untitled category gets a translatable, prettified title");
        assertEquals(new Category(extras.id(), title, 2, false), extras);
    }

    @Test
    void aLaterCategoryWithTheSameIdReplacesTheEarlierOne() {
        parser.read(id("pack"), json("{ \"categories\": [{ \"id\": \"main\", \"order\": 1 }] }"));
        parser.read(Identifier.fromNamespaceAndPath("pack", "book2"), json("{ \"categories\": [{ \"id\": \"pack:main\", \"order\": 5 }] }"));
        assertEquals(1, parser.categories().size());
        assertEquals(5, parser.categories().get(Identifier.fromNamespaceAndPath("pack", "main")).order());
    }

    @Test
    void invalidFilesAreReportedAndKeepWhatWasReadBefore() {
        parser.read(id("pack"), json("{ \"title\": \"Kept\", \"categories\": [{ \"id\": \"good\" }, { \"order\": 1 }] }"));
        assertEquals("Kept", parser.title().getString());
        assertEquals(1, parser.categories().size());
        assertEquals(1, problems.size());
        BookProblem problem = problems.getFirst();
        assertTrue(problem.error());
        assertEquals(id("pack"), problem.source());
        assertTrue(problem.message().startsWith("Invalid book file: "), problem.message());
    }

    @Test
    void translatedTitlesUseTheBookLangKey() {
        BookFileParser translated = new BookFileParser(JsonOps.INSTANCE, key -> key.equals("book.pack.book.title"), problems);
        translated.read(id("pack"), json("{ \"title\": \"Inline\" }"));
        TranslatableContents contents = assertInstanceOf(TranslatableContents.class, translated.title().getContents());
        assertEquals("book.pack.book.title", contents.getKey());
    }
}
