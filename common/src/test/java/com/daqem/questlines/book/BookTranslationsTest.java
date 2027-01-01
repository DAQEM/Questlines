package com.daqem.questlines.book;

import com.daqem.questlines.api.EditableType;
import com.daqem.questlines.book.parse.BookParser;
import com.daqem.questlines.book.parse.RewardTypes;
import com.daqem.questlines.book.parse.RichText;
import com.daqem.questlines.book.files.BookFiles;
import com.daqem.questlines.book.reward.Reward;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class BookTranslationsTest {

    @TempDir Path temp;

    @Test
    void namesLanguagesAndFlattensNestedKeys() {
        assertEquals("de_de", BookTranslations.languageOf("lang/de_de.yaml"));
        assertEquals("en_us", BookTranslations.languageOf("lang/en_us.json"));
        assertNull(BookTranslations.languageOf("line/lang"));
        assertNull(BookTranslations.languageOf("lang/sub/x.json"));

        Map<String, String> out = new TreeMap<>();
        BookTranslations.flatten(JsonParser.parseString("""
                {"quest.pack.a": {"title": "A", "description": ["one", "two"]}, "plain": "x"}
                """).getAsJsonObject(), "", out);
        assertEquals(Map.of("quest.pack.a.title", "A", "quest.pack.a.description", "one\ntwo", "plain", "x"), out);
    }

    @Test
    void reportsIncompleteLanguages() {
        BookTranslations translations = new BookTranslations(Map.of(
                "en_us", Map.of("a", "A", "b", "B"),
                "de_de", Map.of("a", "Ah"),
                "fr_fr", Map.of("a", "Ah", "b", "Bé")));
        assertEquals(Map.of("de_de", List.of("b")), translations.incomplete());
        assertTrue(translations.has("b"));
        assertFalse(translations.has("c"));
    }

    @Test
    void bookFilesReadLangFilesInsteadOfQuests() throws Exception {
        Path root = temp.resolve("book");
        Files.createDirectories(root.resolve("pack/lang"));
        Files.writeString(root.resolve("pack/lang/de_de.yaml"), """
                quest.pack.line.a:
                  title: Erste Aufgabe
                """);
        Files.writeString(root.resolve("pack/lang/en_us.json"), "{\"quest.pack.line.a.title\": \"First task\"}");
        var files = new BookFiles(root);
        files.readOverrides();
        assertTrue(files.documents.isEmpty(), files.documents::toString);
        assertEquals("Erste Aufgabe", files.lang.get("de_de").get("quest.pack.line.a.title"));
        assertEquals("First task", files.lang.get("en_us").get("quest.pack.line.a.title"));
    }

    @Test
    void translatedKeysReplaceInlineText() {
        Map<Identifier, JsonObject> files = new LinkedHashMap<>();
        files.put(Identifier.parse("pack:line/a"), JsonParser.parseString(
                "{\"title\": \"**First** task\", \"subtitle\": \"Kept\", \"description\": \"Line one\\nLine two\"}").getAsJsonObject());
        Set<String> keys = Set.of("quest.pack.line.a.title", "quest.pack.line.a.description");
        QuestBook book = new BookParser(JsonOps.INSTANCE).translations(keys::contains).parse(files);
        Quest quest = book.quest(Identifier.parse("pack:line/a"));

        TranslatableContents title = assertInstanceOf(TranslatableContents.class, quest.title().getContents());
        assertEquals("quest.pack.line.a.title", title.getKey());
        assertEquals("First task", title.getFallback());
        assertEquals("Kept", quest.subtitle().getString());
        assertEquals(1, quest.description().size());
        TranslatableContents description = assertInstanceOf(TranslatableContents.class, quest.description().getFirst().getContents());
        assertEquals("Line one\nLine two", description.getFallback());
    }

    @Test
    void translatedDescriptionsKeepMarkdownAndPagesAndRenderLikeInlineText() {
        Map<Identifier, JsonObject> files = new LinkedHashMap<>();
        files.put(Identifier.parse("pack:line/a"), JsonParser.parseString(
                "{\"description\": [\"Read **this**\", \"---\", \"See [[b]]\"]}").getAsJsonObject());
        files.put(Identifier.parse("pack:line/b"), JsonParser.parseString("{}").getAsJsonObject());
        QuestBook book = new BookParser(JsonOps.INSTANCE).translations(Set.of("quest.pack.line.a.description")::contains).parse(files);
        Quest quest = book.quest(Identifier.parse("pack:line/a"));

        TranslatableContents description = assertInstanceOf(TranslatableContents.class, quest.description().getFirst().getContents());
        assertEquals("Read **this**\n---\nSee [[b]]", description.getFallback(), "the fallback is the Markdown source");

        Map<String, String> german = Map.of("quest.pack.line.a.description", "Lies **das**\n---\nSiehe [[b|B]]");
        List<Component> lines = RichText.expand(quest.description(), quest.id(), german::getOrDefault);
        assertEquals(List.of("Lies das", "---", "Siehe B"), lines.stream().map(Component::getString).toList());
        assertTrue(lines.getFirst().getSiblings().get(1).getStyle().isBold(), lines::toString);
        ClickEvent click = lines.get(2).getSiblings().get(1).getStyle().getClickEvent();
        assertEquals(new ClickEvent.RunCommand("/questlines open pack:line/b"), click);

        // A language without the key falls back to the source, rendered the same way.
        List<Component> fallback = RichText.expand(quest.description(), quest.id(), (key, text) -> text);
        assertEquals(List.of("Read this", "---", "See B"), fallback.stream().map(Component::getString).toList());
    }

    /** A reward that keeps its title; real reward types need the running mod for their type ids. */
    private static final class TitledReward extends Reward {
        TitledReward(@Nullable Component title) {
            super(title, null);
        }

        @Override
        public Identifier type() {
            return Identifier.parse("test:titled");
        }

        @Override
        public void grant(ServerPlayer player) {
        }

        @Override
        protected Component describe() {
            return Component.literal("untitled");
        }

        @Override
        protected net.minecraft.world.item.@Nullable ItemStackTemplate defaultIcon() {
            return null;
        }
    }

    @Test
    void rewardTitlesAreTranslatable() {
        RewardTypes.register("test:titled", EditableType.EMPTY,
                (context, json, title, icon) -> new TitledReward(title));
        Map<Identifier, JsonObject> files = new LinkedHashMap<>();
        files.put(Identifier.parse("pack:reward_tables/loot"), JsonParser.parseString("""
                {"rewards": [{"type": "test:titled", "title": "Table entry"}, {"type": "test:titled", "weight": 2, "title": "Other"}]}
                """).getAsJsonObject());
        files.put(Identifier.parse("pack:line/a"), JsonParser.parseString("""
                {"rewards": [{"type": "test:titled", "title": "Some *XP*"}, {"type": "test:titled", "title": "Untranslated"},
                             {"type": "test:titled"}]}
                """).getAsJsonObject());
        Set<String> keys = Set.of("quest.pack.line.a.reward.0.title", "reward_table.pack.loot.entry.1.title");
        QuestBook book = new BookParser(JsonOps.INSTANCE).translations(keys::contains).parse(files);
        Quest quest = book.quest(Identifier.parse("pack:line/a"));

        TranslatableContents first = assertInstanceOf(TranslatableContents.class, quest.rewards().get(0).displayText().getContents());
        assertEquals("quest.pack.line.a.reward.0.title", first.getKey());
        assertEquals("Some XP", first.getFallback());
        assertEquals("Untranslated", quest.rewards().get(1).displayText().getString());
        assertEquals("untitled", quest.rewards().get(2).displayText().getString());

        var entries = book.rewardTable(Identifier.parse("pack:loot")).entries();
        assertEquals("Table entry", entries.get(0).reward().displayText().getString());
        TranslatableContents entry = assertInstanceOf(TranslatableContents.class, entries.get(1).reward().displayText().getContents());
        assertEquals("reward_table.pack.loot.entry.1.title", entry.getKey());
    }

    @Test
    void knownIncludesTheGamesLanguage() {
        assertTrue(BookTranslations.known("block.minecraft.stone"));
        assertFalse(BookTranslations.known("questlines.test.no_such_key"));
    }
}
