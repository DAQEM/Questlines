package com.daqem.questlines.importer.ftb;

import com.daqem.questlines.importer.ImportReport;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FtbChapterConverterTest {

    private final FtbFixture fixture = new FtbFixture();

    private FtbFixture.Parts write() {
        FtbFixture.Parts parts = fixture.parts();
        parts.index().chapters.forEach(parts.chapters()::write);
        return parts;
    }

    @Test
    void writesTheQuestlineAndEveryQuest() {
        fixture.group("{ id: \"00000000000000A1\", title: \"Main\" }")
                .chapter("start", """
                        { id: "00000000000000C1", group: "00000000000000A1", title: "Start", subtitle: ["Begin here"],
                          icon: "minecraft:oak_sapling", order_index: 3, autofocus_id: "0000000000000E02",
                          quests: [{ id: "0000000000000E01", title: "One" }, { id: "0000000000000E02", title: "Two" }] }""");
        FtbFixture.Parts parts = write();
        JsonObject line = parts.document("start/_questline");
        assertEquals(FtbFixture.snbt("""
                { title: "Start", icon: "minecraft:oak_sapling", order: 3, category: "main", description: "Begin here", focus: "two" }"""), line);
        assertEquals("One", parts.document("start/one").get("title").getAsString());
        assertEquals("Two", parts.document("start/two").get("title").getAsString());
    }

    @Test
    void focusOnAQuestOfAnotherChapterIsIgnored() {
        fixture.chapter("a", "{ id: \"00000000000000C1\", autofocus_id: \"0000000000000F01\" }")
                .chapter("b", "{ id: \"00000000000000C2\", quests: [{ id: \"0000000000000F01\" }] }");
        assertFalse(write().document("a/_questline").has("focus"));
    }

    @Test
    void defaultsThatDifferFromTheBookAreWritten() {
        fixture.data("{ default_quest_shape: \"square\" }")
                .chapter("c", """
                        { id: "00000000000000C1", default_quest_shape: "diamond", default_quest_size: 1.5d,
                          hide_quest_until_deps_visible: true, hide_quest_details_until_startable: true,
                          require_sequential_tasks: true, progression_mode: "flexible" }""");
        JsonObject defaults = write().document("c/_questline").getAsJsonObject("defaults");
        assertEquals(FtbFixture.snbt("""
                { shape: "diamond", size: 1.5d, visibility: "requirements_visible", hide_details_until_unlocked: true,
                  objectives_order: "sequential", progress_before_unlock: true }"""), defaults);
    }

    @Test
    void defaultsEqualToTheBookAreLeftOut() {
        fixture.data("{ default_quest_shape: \"square\", progression_mode: \"flexible\" }")
                .chapter("c", "{ id: \"00000000000000C1\", default_quest_shape: \"rsquare\", progression_mode: \"default\" }");
        assertFalse(write().document("c/_questline").has("defaults"));
    }

    @Test
    void unsupportedChapterFeaturesAreReported() {
        fixture.chapter("c", """
                { id: "00000000000000C1", always_invisible: true, hide_text_until_complete: true,
                  images: [{ image: "a" }, { image: "b" }],
                  quests: [{ id: "0000000000000E01", title: "Linked" }],
                  quest_links: [{ id: "0000000000000101", linked_quest: "0000000000000E01" }] }""");
        JsonObject line = write().document("c/_questline");
        assertEquals("never", line.getAsJsonObject("defaults").get("visibility").getAsString());
        ImportReport report = fixture.report;
        assertTrue(FtbFixture.reported(report, ImportReport.Severity.APPROXIMATED, "chapter 00000000000000C1", "always_invisible"));
        assertTrue(FtbFixture.reported(report, ImportReport.Severity.UNMAPPED, "chapter 00000000000000C1", "hide_text_until_complete"));
        assertEquals("2 chapter image(s): image decorations are not supported yet", FtbFixture.reason(report, "images"));
        assertEquals("Linked nodes are not supported yet; the quest stays in pack:c", FtbFixture.reason(report, "quest link"));
    }

    @Test
    void oneCompletableDependentMakesAnExclusiveGroup() {
        fixture.chapter("c", """
                { id: "00000000000000C1", quests: [
                  { id: "0000000000000E01", title: "Path", max_completable_dependents: 1 }
                  { id: "0000000000000E02", title: "Left", dependencies: ["0000000000000E01"] }
                  { id: "0000000000000E03", title: "Right", dependencies: ["0000000000000E01"] }
                ] }""");
        FtbFixture.Parts parts = write();
        assertEquals("c_path", parts.document("c/left").get("exclusive_group").getAsString());
        assertEquals("c_path", parts.document("c/right").get("exclusive_group").getAsString());
        assertFalse(parts.document("c/path").has("exclusive_group"));
    }

    @Test
    void aSingleDependentNeedsNoGroupAndHigherLimitsAreReported() {
        fixture.chapter("c", """
                { id: "00000000000000C1", quests: [
                  { id: "0000000000000E01", title: "Lonely", max_completable_dependents: 1 }
                  { id: "0000000000000E02", title: "Only", dependencies: ["0000000000000E01"] }
                  { id: "0000000000000E03", title: "Many", max_completable_dependents: 2 }
                ] }""");
        FtbFixture.Parts parts = write();
        assertFalse(parts.document("c/only").has("exclusive_group"));
        assertEquals("Only 1 can be mapped (to an exclusive group); 2 of its dependents may be completed in FTB Quests",
                FtbFixture.reason(fixture.report, "max_completable_dependents"));
    }

    @Test
    void aQuestInTwoExclusiveChoicesKeepsTheFirst() {
        fixture.chapter("c", """
                { id: "00000000000000C1", quests: [
                  { id: "0000000000000E01", title: "A", max_completable_dependents: 1 }
                  { id: "0000000000000E02", title: "B", max_completable_dependents: 1 }
                  { id: "0000000000000E03", title: "Both", dependencies: ["0000000000000E01", "0000000000000E02"] }
                  { id: "0000000000000E04", title: "Other A", dependencies: ["0000000000000E01"] }
                  { id: "0000000000000E05", title: "Other B", dependencies: ["0000000000000E02"] }
                ] }""");
        FtbFixture.Parts parts = write();
        assertEquals("c_a", parts.document("c/both").get("exclusive_group").getAsString());
        assertEquals("c_b", parts.document("c/other_b").get("exclusive_group").getAsString());
        assertEquals("Belongs to more than one mutually exclusive choice; kept c_a", FtbFixture.reason(fixture.report, "exclusive_group"));
    }
}
