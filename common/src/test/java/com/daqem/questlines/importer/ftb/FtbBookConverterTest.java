package com.daqem.questlines.importer.ftb;

import com.daqem.questlines.importer.ImportOptions;
import com.daqem.questlines.importer.ImportReport;
import com.daqem.questlines.importer.ImportResult;
import com.google.gson.JsonObject;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class FtbBookConverterTest {

    private final FtbFixture fixture = new FtbFixture();

    private ImportResult convert() {
        return FtbBookConverter.convert(fixture.pack, new ImportOptions("pack"));
    }

    private static JsonObject doc(ImportResult result, String path) {
        JsonObject document = result.documents().get(Identifier.fromNamespaceAndPath("pack", path));
        assertNotNull(document, "missing " + path + " in " + result.documents().keySet());
        return document;
    }

    @Test
    void anEmptyPackIsABookWithTeamScope() {
        ImportResult result = convert();
        assertEquals(Set.of(Identifier.fromNamespaceAndPath("pack", "book")), result.documents().keySet());
        assertEquals(FtbFixture.snbt("{ defaults: { scope: \"team\" } }"), doc(result, "book"));
        assertTrue(result.lang().isEmpty());
        assertEquals(List.of("pack:book"), result.ids().documents);
        assertEquals("0 categories, 0 questlines, 0 reward tables", result.report().countsLine());
    }

    @Test
    void bookDefaultsComeFromDataSnbt() {
        fixture.data("{ default_quest_shape: \"diamond\", default_autoclaim_rewards: \"enabled\", progression_mode: \"flexible\" }");
        assertEquals(FtbFixture.snbt("{ defaults: { scope: \"team\", shape: \"diamond\", claim: \"auto\", progress_before_unlock: true } }"),
                doc(convert(), "book"));
    }

    @Test
    void groupsBecomeCategories() {
        fixture.group("{ id: \"00000000000000A1\", title: \"Main\", icon: \"minecraft:stone\" }")
                .group("{ id: \"00000000000000A2\" }");
        ImportResult result = convert();
        assertEquals("[{\"id\":\"main\",\"title\":\"Main\",\"order\":0},{\"id\":\"group\",\"order\":1}]",
                doc(result, "book").get("categories").toString());
        assertTrue(FtbFixture.reported(result.report(), ImportReport.Severity.INFO, "chapter_group 00000000000000A1", "icon"));
        assertEquals("pack:main", result.ids().categories.get("00000000000000A1"));
    }

    @Test
    void chaptersTablesAndQuestsAreAllWritten() {
        fixture.chapter("start", "{ id: \"00000000000000C1\", quests: [{ id: \"0000000000000E01\", title: \"One\", tasks: [{ type: \"checkmark\" }] }] }")
                .table("loot", "{ id: \"00000000000000D1\", rewards: [{ type: \"xp\" }] }");
        ImportResult result = convert();
        assertEquals(List.of("pack:book", "pack:reward_tables/loot", "pack:start/_questline", "pack:start/one"), result.ids().documents);
        assertEquals("checkmark", doc(result, "start/one").getAsJsonArray("objectives").get(0).getAsJsonObject().get("type").getAsString());
        assertEquals("1 objectives, 1 quests, 0 categories, 1 questlines, 1 reward tables", result.report().countsLine());
    }

    @Test
    void fileLevelSettingsAreReported() {
        fixture.data("""
                { emergency_items: [{ id: "minecraft:bread" }], drop_loot_crates: true, title: "My Pack", default_reward_team: true }""");
        fixture.pack.errors.add("broken.snbt: bad");
        ImportReport report = convert().report();
        assertTrue(FtbFixture.reported(report, ImportReport.Severity.UNMAPPED, "file", "emergency_items"));
        assertTrue(FtbFixture.reported(report, ImportReport.Severity.INFO, "file", "drop_loot_crates"));
        assertTrue(FtbFixture.reason(report, "title").startsWith("Book title 'My Pack' not imported"));
        assertTrue(FtbFixture.reported(report, ImportReport.Severity.APPROXIMATED, "file", "default_reward_team"));
        assertEquals("Could not be read: broken.snbt: bad", FtbFixture.reason(report, "file"));
        assertTrue(report.render().contains("- Source format: FTB Quests (SNBT). Inline text uses locale en_us."));
    }

    @Test
    void englishInlineTextNeedsOnlyTheOtherLangFiles() {
        fixture.chapter("c", "{ id: \"00000000000000C1\" }")
                .lang("en_us", "chapter.00000000000000C1.title", "Start")
                .lang("de_de", "chapter.00000000000000C1.title", "Anfang");
        ImportResult result = convert();
        assertEquals("Start", doc(result, "c/_questline").get("title").getAsString());
        assertEquals(Set.of("de_de"), result.lang().keySet());
        assertEquals("Anfang", result.lang().get("de_de").get("questline.pack.c.title"));
        assertEquals("Wrote lang files for de_de; inline text uses en_us", FtbFixture.reason(result.report(), "translations"));
    }

    @Test
    void nonEnglishInlineTextKeepsItsLangFileWhenEnglishExists() {
        fixture.data("{ fallback_locale: \"de_de\" }")
                .chapter("c", "{ id: \"00000000000000C1\" }")
                .lang("en_us", "chapter.00000000000000C1.title", "Start")
                .lang("de_de", "chapter.00000000000000C1.title", "Anfang");
        ImportResult result = convert();
        assertEquals("Anfang", doc(result, "c/_questline").get("title").getAsString());
        assertEquals(Set.of("de_de", "en_us"), result.lang().keySet());
    }
}
