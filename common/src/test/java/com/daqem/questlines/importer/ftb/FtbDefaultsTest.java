package com.daqem.questlines.importer.ftb;

import com.daqem.questlines.importer.ImportReport;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** {@link FtbFileDefaults}, {@link FtbChapterDefaults} and {@link FtbConversion#id}. */
class FtbDefaultsTest {

    private static final String CHAPTER = "{ id: \"00000000000000C1\" }";

    @Test
    void fileDefaultsReadDataSnbt() {
        FtbFileDefaults file = FtbFileDefaults.of(FtbFixture.snbt("""
                { default_quest_shape: "diamond", progression_mode: "flexible", default_autoclaim_rewards: "no_toast",
                  default_consume_items: true, default_reward_team: 1b }"""));
        assertEquals(new FtbFileDefaults("diamond", true, "no_toast", true, true), file);
    }

    @Test
    void fileDefaultsOfAnEmptyFile() {
        FtbFileDefaults file = FtbFileDefaults.of(FtbFixture.snbt("{}"));
        assertEquals(new FtbFileDefaults("", false, "disabled", false, false), file);
        assertEquals("disabled", FtbFileDefaults.of(FtbFixture.snbt("{ default_autoclaim_rewards: \"default\" }")).autoclaim());
        assertFalse(FtbFileDefaults.of(FtbFixture.snbt("{ progression_mode: \"linear\" }")).flexible());
    }

    @Test
    void chapterWithoutSettingsInheritsTheFile() {
        FtbFixture fixture = new FtbFixture()
                .data("{ default_quest_shape: \"square\", progression_mode: \"flexible\", default_consume_items: true }")
                .chapter("c", CHAPTER);
        FtbConversion conversion = fixture.assigned();
        FtbChapterDefaults defaults = FtbChapterDefaults.of(conversion.index().chapters.getFirst(), conversion);
        assertEquals(new FtbChapterDefaults("square", 1.0, "always", false, false, true, false, true), defaults);
    }

    @Test
    void chapterSettingsOverrideTheFile() {
        FtbFixture fixture = new FtbFixture()
                .data("{ default_quest_shape: \"square\", progression_mode: \"flexible\", default_consume_items: true }")
                .chapter("c", """
                        { id: "00000000000000C1", default_quest_shape: "diamond", default_quest_size: 2.0d,
                          hide_quest_until_deps_complete: true, hide_quest_details_until_startable: true,
                          require_sequential_tasks: true, progression_mode: "linear", default_repeatable_quest: true,
                          consume_items: false }""");
        FtbConversion conversion = fixture.assigned();
        FtbChapterDefaults defaults = FtbChapterDefaults.of(conversion.index().chapters.getFirst(), conversion);
        assertEquals(new FtbChapterDefaults("diamond", 2.0, "unlocked", true, true, false, true, false), defaults);
    }

    @Test
    void chapterVisibilityPrefersTheStrongestHiding() {
        assertEquals("never", visible("always_invisible: true, hide_quest_until_deps_complete: true"));
        assertEquals("unlocked", visible("hide_quest_until_deps_complete: true, hide_quest_until_deps_visible: true"));
        assertEquals("requirements_visible", visible("hide_quest_until_deps_visible: true"));
        assertEquals("always", visible(""));
    }

    @Test
    void nonPositiveChapterSizeBecomesOneAndOddShapesAreReported() {
        FtbFixture fixture = new FtbFixture().chapter("c", "{ id: \"00000000000000C1\", default_quest_size: 0.0d, default_quest_shape: \"gear\" }");
        FtbConversion conversion = fixture.assigned();
        FtbChapterDefaults defaults = FtbChapterDefaults.of(conversion.index().chapters.getFirst(), conversion);
        assertEquals(1.0, defaults.size());
        assertEquals("hexagon", defaults.shape());
        assertTrue(FtbFixture.reported(fixture.report, ImportReport.Severity.APPROXIMATED, "chapter 00000000000000C1", "shape"));
        assertEquals("pack:c", fixture.report.entries().getFirst().target());
    }

    @Test
    void conversionIdsUseTheTargetNamespace() {
        FtbConversion conversion = new FtbFixture().conversion();
        assertEquals("pack:reward_tables/loot", conversion.id("reward_tables/loot").toString());
        assertEquals("pack", conversion.ns());
    }

    private static String visible(String settings) {
        FtbFixture fixture = new FtbFixture().chapter("c", "{ id: \"00000000000000C1\"" + (settings.isEmpty() ? "" : ", " + settings) + " }");
        FtbConversion conversion = fixture.assigned();
        return FtbChapterDefaults.of(conversion.index().chapters.getFirst(), conversion).visible();
    }
}
