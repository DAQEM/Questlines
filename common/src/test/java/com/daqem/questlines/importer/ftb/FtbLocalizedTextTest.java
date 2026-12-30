package com.daqem.questlines.importer.ftb;

import com.daqem.questlines.importer.ImportReport;
import com.daqem.questlines.importer.ImportValidator;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class FtbLocalizedTextTest {

    private static final String QUEST = "0000000000000E01";
    private static final ImportValidator NO_COMPONENTS = new ImportValidator() {
        @Override
        public @Nullable String text(JsonElement component) {
            return "Components are off";
        }
    };

    private static FtbLocalizedText text(FtbFixture fixture) {
        return new FtbLocalizedText(fixture.pack, fixture.validator, fixture.report);
    }

    private static FtbLocalizedText.Owner quest(String nbt) {
        return new FtbLocalizedText.Owner("quest", QUEST, FtbFixture.snbt(nbt));
    }

    @Test
    void primaryLocaleFollowsTheFallbackLocaleWhenThePackHasIt() {
        assertEquals("en_us", text(new FtbFixture()).primaryLocale());
        assertEquals("de_de", text(new FtbFixture().data("{ fallback_locale: \"DE_DE\" }")).primaryLocale(), "without lang files the setting wins");
        assertEquals("de_de", text(new FtbFixture().data("{ fallback_locale: \"de_de\" }")
                .lang("de_de", "k", "v").lang("en_us", "k", "v")).primaryLocale());
        assertEquals("en_us", text(new FtbFixture().data("{ fallback_locale: \"fr_fr\" }")
                .lang("de_de", "k", "v").lang("en_us", "k", "v")).primaryLocale(), "a missing locale falls back to English");
        assertEquals("de_de", text(new FtbFixture().lang("de_de", "k", "v").lang("nl_nl", "k", "v")).primaryLocale(),
                "without English the first locale is used");
    }

    @Test
    void rawPrefersThePrimaryLocaleThenOtherLocalesThenInlineFields() {
        FtbFixture fixture = new FtbFixture()
                .lang("de_de", "quest." + QUEST + ".title", "Deutsch")
                .lang("de_de", "quest." + QUEST + ".quest_subtitle", "Untertitel")
                .lang("en_us", "quest." + QUEST + ".title", "English");
        FtbLocalizedText text = text(fixture);
        FtbLocalizedText.Owner owner = quest("{ title: \"Inline\", description: [\"a\"], translate: { other: \"Nested\" } }");
        assertEquals("English", text.raw(owner, "title", "title").getAsString());
        assertEquals("Untertitel", text.raw(owner, "quest_subtitle", "subtitle").getAsString());
        assertEquals("[\"a\"]", text.raw(owner, "quest_desc", "description").toString());
        assertEquals("Nested", text.raw(owner, "other", "missing").getAsString(), "reward table rewards keep text under translate");
        assertNull(text.raw(owner, "nothing", "nothing"));
    }

    @Test
    void plainTitlePrefersEnglishAndDropsFormatting() {
        FtbFixture fixture = new FtbFixture().data("{ fallback_locale: \"de_de\" }")
                .lang("de_de", "quest." + QUEST + ".title", "Deutsch")
                .lang("en_us", "quest." + QUEST + ".title", "&lBold &cRed");
        assertEquals("Bold Red", text(fixture).plainTitle(quest("{}")));
        assertEquals("Inline", text(new FtbFixture()).plainTitle(quest("{ title: \"&aInline\" }")));
        assertEquals("", text(new FtbFixture()).plainTitle(quest("{}")));
    }

    @Test
    void singleConvertsFormattingAndTranslationKeys() {
        FtbLocalizedText text = text(new FtbFixture());
        assertEquals(new JsonPrimitive("**Bold**"), text.single(quest("{ title: \"&lBold\" }"), "title", "title", "t", null));
        assertEquals(new JsonPrimitive("a\nb"), text.single(quest("{ title: [\"a\", \"b\"] }"), "title", "title", "t", null));
        JsonObject translated = text.single(quest("{ title: \"{item.minecraft.stone}\" }"), "title", "title", "t", null).getAsJsonObject();
        assertEquals("item.minecraft.stone", translated.get("translate").getAsString());
        JsonObject colored = text.single(quest("{ title: \"&cRed\" }"), "title", "title", "t", null).getAsJsonObject();
        assertEquals("red", colored.getAsJsonArray("extra").get(0).getAsJsonObject().get("color").getAsString());
        assertNull(text.single(quest("{ title: \"\" }"), "title", "title", "t", null));
        assertNull(text.single(quest("{}"), "title", "title", "t", null));
    }

    @Test
    void invalidComponentsBecomePlainEscapedText() {
        FtbFixture fixture = new FtbFixture();
        fixture.validator = NO_COMPONENTS;
        FtbLocalizedText text = text(fixture);
        assertEquals(new JsonPrimitive("Red\\*"), text.convert("&cRed*", "quest 1", "pack:a/b"));
        ImportReport.Entry entry = fixture.report.entries().getFirst();
        assertEquals(ImportReport.Severity.APPROXIMATED, entry.severity());
        assertEquals("text", entry.what());
        assertEquals("Formatting dropped: Components are off", entry.reason());
        assertEquals(new JsonPrimitive("plain"), text.convert("plain", "quest 1", "pack:a/b"), "Markdown strings are not validated");
        assertEquals(1, fixture.report.entries().size());
    }

    @Test
    void multiJoinsLinesTrimsBlanksAndDropsImages() {
        FtbFixture fixture = new FtbFixture();
        FtbLocalizedText text = text(fixture);
        JsonElement description = text.multi(quest("""
                { description: ["", "First", "{image:minecraft:textures/a.png}", "{@pagebreak}", "&lSecond", "", ""] }"""),
                "quest_desc", "description", "pack:a/b", "quest.pack.a.b.description");
        assertEquals(new JsonPrimitive("First\n---\n**Second**"), description);
        assertTrue(FtbFixture.reported(fixture.report, ImportReport.Severity.UNMAPPED, "quest " + QUEST, "quest_desc"));
        assertTrue(FtbFixture.reason(fixture.report, "quest_desc").startsWith("Dropped image line"));

        assertEquals(new JsonPrimitive("one\ntwo"), text.multi(quest("{ description: \"one\\ntwo\" }"),
                "quest_desc", "description", "t", "k"), "a single string is split on line breaks");
        assertNull(text.multi(quest("{ description: [\"\", \" \"] }"), "quest_desc", "description", "t", "k"));
        assertNull(text.multi(quest("{}"), "quest_desc", "description", "t", "k"));
    }

    @Test
    void multiBecomesAListWhenALineNeedsAComponent() {
        FtbLocalizedText text = text(new FtbFixture());
        JsonElement description = text.multi(quest("{ description: [\"Plain\", \"&cRed\", \"{\\\"text\\\":\\\"json\\\"}\"] }"),
                "quest_desc", "description", "t", "k");
        JsonArray lines = description.getAsJsonArray();
        assertEquals(3, lines.size());
        assertEquals("Plain", lines.get(0).getAsString());
        assertTrue(lines.get(1).isJsonObject());
        assertEquals("json", lines.get(2).getAsJsonObject().get("text").getAsString());
    }

    @Test
    void invalidComponentLinesAreKeptAsPlainText() {
        FtbFixture fixture = new FtbFixture();
        fixture.validator = NO_COMPONENTS;
        JsonElement description = text(fixture).multi(quest("{ description: [\"&cRed\", \"Plain\"] }"), "quest_desc", "description", "t", "k");
        assertEquals(new JsonPrimitive("Red\nPlain"), description);
        assertEquals("Line kept as plain text: Components are off", FtbFixture.reason(fixture.report, "quest_desc"));
    }

    @Test
    void translationsAreRecordedOnlyForPacksWithSeveralLocales() {
        FtbFixture single = new FtbFixture().lang("en_us", "quest." + QUEST + ".title", "Hello");
        FtbLocalizedText one = text(single);
        one.single(quest("{}"), "title", "title", "t", "quest.pack.c.q.title");
        assertTrue(one.lang().isEmpty());

        FtbFixture fixture = new FtbFixture()
                .lang("en_us", "quest." + QUEST + ".title", "&lHello")
                .lang("de_de", "quest." + QUEST + ".title", "&lHallo")
                .lang("nl_nl", "quest." + QUEST + ".title", "{item.minecraft.stone}");
        FtbLocalizedText text = text(fixture);
        assertEquals(new JsonPrimitive("**Hello**"), text.single(quest("{}"), "title", "title", "t", "quest.pack.c.q.title"));
        assertEquals(Map.of("quest.pack.c.q.title", "§lHello"), text.lang().get("en_us"));
        assertEquals(Map.of("quest.pack.c.q.title", "§lHallo"), text.lang().get("de_de"));
        assertFalse(text.lang().containsKey("nl_nl"), "translation keys are carried by the inline text");
    }

    @Test
    void translatedDescriptionsAreEscapedMarkdownWithPageBreaks() {
        FtbFixture fixture = new FtbFixture()
                .lang("en_us", "quest." + QUEST + ".quest_desc", "a_*b\n{image:x}\n{@pagebreak}\nc")
                .lang("de_de", "quest." + QUEST + ".quest_desc", "d");
        FtbLocalizedText text = text(fixture);
        text.translations(quest("{}"), "quest_desc", "quest.pack.c.q.description");
        assertEquals("a\\_\\*b\n---\nc", text.lang().get("en_us").get("quest.pack.c.q.description"));
        assertEquals("d", text.lang().get("de_de").get("quest.pack.c.q.description"));
    }

    @Test
    void ownerSourceNamesTypeAndHex() {
        assertEquals("quest " + QUEST, quest("{}").source());
    }
}
