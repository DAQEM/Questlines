package com.daqem.questlines.importer.ftb;

import com.daqem.questlines.importer.ImportIdMap;
import com.daqem.questlines.importer.ImportReport;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FtbQuestConverterTest {

    private static final String Q = "0000000000000E0";

    private final FtbFixture fixture = new FtbFixture();

    /** Converts quest {@code E0<n>} of a pack whose chapter {@code c} holds {@code quests}. */
    private JsonObject convert(int n, String chapterSettings, String... quests) {
        fixture.chapter("c", "{ id: \"00000000000000C1\"" + chapterSettings + ", quests: [" + String.join("\n", quests) + "] }");
        FtbFixture.Parts parts = fixture.parts();
        FtbIndex.QuestRef ref = parts.index().questsByHex.get(Q + n);
        return parts.quests().convert(ref, FtbChapterDefaults.of(ref.chapter, parts.conversion()));
    }

    private JsonObject convert(String quest) {
        return convert(1, "", quest);
    }

    private static String quest(int n, String fields) {
        return "{ id: \"" + Q + n + "\", title: \"Quest " + n + "\"" + (fields.isEmpty() ? "" : ", " + fields) + " }";
    }

    @Test
    void aMinimalQuest() {
        JsonObject quest = convert(quest(1, ""));
        assertEquals(FtbFixture.snbt("{ title: \"Quest 1\", position: [0, 0] }"), quest);
        assertEquals("Has no tasks: completes as soon as it unlocks", FtbFixture.reason(fixture.report, "tasks"));
        assertEquals(1, fixture.report.count("quests"));
    }

    @Test
    void textLayoutObjectivesAndRewards() {
        JsonObject quest = convert(quest(1, """
                subtitle: "Sub", description: ["Line"], icon: "minecraft:apple", x: 1.5d, y: -2.0d, size: 2.0d, shape: "diamond",
                tasks: [{ type: "checkmark" }], rewards: [{ type: "xp" }]"""));
        assertEquals("Sub", quest.get("subtitle").getAsString());
        assertEquals("Line", quest.get("description").getAsString());
        assertEquals("minecraft:apple", quest.get("icon").getAsString());
        assertEquals("[1.5,-2]", quest.get("position").toString());
        assertEquals(2, quest.get("size").getAsInt());
        assertEquals("diamond", quest.get("shape").getAsString());
        assertEquals(1, quest.getAsJsonArray("objectives").size());
        assertEquals(1, quest.getAsJsonArray("rewards").size());
    }

    @Test
    void layoutEqualToTheChapterDefaultsIsLeftOut() {
        JsonObject quest = convert(1, ", default_quest_size: 2.0d, default_quest_shape: \"square\"",
                quest(1, "size: 2.0d, shape: \"rsquare\""));
        assertFalse(quest.has("size"));
        assertFalse(quest.has("shape"));
    }

    @Test
    void aliasesComeFromIdsInOtherChapters() {
        ImportIdMap previous = new ImportIdMap(FtbQuestsImporter.ID, "pack");
        previous.quests.put(Q + 1, "pack:old/quest_1");
        fixture.previous = previous;
        assertEquals("[\"pack:old/quest_1\"]", convert(quest(1, "")).get("aliases").toString());
    }

    @Test
    void requirementsPointToQuestsAndChapters() {
        fixture.chapter("other", "{ id: \"00000000000000C2\", quests: [{ id: \"0000000000000F01\", title: \"Far\" }] }");
        JsonObject quest = convert(2, "", quest(1, ""), quest(2,
                "dependencies: [\"" + Q + "1\", \"0000000000000F01\", \"00000000000000C2\", \"" + Q + "2\", \"0000000000000BAD\"]"));
        assertEquals("[\"quest_1\",\"other/far\",\"@other\"]", quest.get("requires").toString());
        assertFalse(quest.has("requirement_mode"));
        assertTrue(FtbFixture.reported(fixture.report, ImportReport.Severity.UNMAPPED, "quest " + Q + "2", "dependency 0000000000000BAD"));
    }

    @Test
    void requirementModesAndStates() {
        String deps = "dependencies: [\"" + Q + "1\", \"" + Q + "2\", \"" + Q + "3\"]";
        assertEquals("any", convert(4, "", quest(1, ""), quest(2, ""), quest(3, ""),
                quest(4, deps + ", dependency_requirement: \"one_completed\"")).get("requirement_mode").getAsString());
    }

    @Test
    void atLeastAndStartedRequirements() {
        String deps = "dependencies: [\"" + Q + "1\", \"" + Q + "2\", \"" + Q + "3\"]";
        JsonObject quest = convert(4, "", quest(1, ""), quest(2, ""), quest(3, ""),
                quest(4, deps + ", min_required_dependencies: 2, dependency_requirement: \"all_started\""));
        assertEquals("at_least:2", quest.get("requirement_mode").getAsString());
        assertEquals("started", quest.get("requirement_state").getAsString());
    }

    @Test
    void visibilityDiffersFromTheChapterOnlyWhenSet() {
        assertEquals("completed", convert(quest(1, "invisible: true")).get("visibility").getAsString());
    }

    @Test
    void hiddenUntilRequirementsComplete() {
        assertEquals("unlocked", convert(quest(1, "hide_until_deps_complete: true")).get("visibility").getAsString());
    }

    @Test
    void legacyHideMeansUntilRequirementsAreVisible() {
        assertEquals("requirements_visible", convert(quest(1, "hide: true")).get("visibility").getAsString());
    }

    @Test
    void questsCanBeShownInAHidingChapter() {
        JsonObject quest = convert(1, ", hide_quest_until_deps_complete: true", quest(1, "hide_until_deps_complete: false"));
        assertEquals("always", quest.get("visibility").getAsString());
        JsonObject inherited = new FtbQuestConverterTest().convert(1, ", hide_quest_until_deps_complete: true", quest(1, ""));
        assertFalse(inherited.has("visibility"));
    }

    @Test
    void detailsAndUnsupportedVisibility() {
        JsonObject quest = convert(quest(1, "hide_details_until_startable: true, invisible_until_tasks: 2, hide_text_until_complete: true"));
        assertTrue(quest.get("hide_details_until_unlocked").getAsBoolean());
        assertTrue(FtbFixture.reported(fixture.report, ImportReport.Severity.UNMAPPED, "quest " + Q + "1", "invisible_until_tasks"));
        assertTrue(FtbFixture.reported(fixture.report, ImportReport.Severity.UNMAPPED, "quest " + Q + "1", "hide_text_until_complete"));
    }

    @Test
    void behaviour() {
        JsonObject quest = convert(quest(1, """
                optional: true, tags: [" Boss ", "boss", "loot"], custom_id: "Special", require_sequential_tasks: true,
                progression_mode: "flexible", can_repeat: true, repeat_cooldown: 60, guide_page: "https://example.com\""""));
        assertTrue(quest.get("optional").getAsBoolean());
        assertEquals("[\"boss\",\"loot\",\"special\"]", quest.get("tags").toString());
        assertEquals("sequential", quest.get("objectives_order").getAsString());
        assertTrue(quest.get("progress_before_unlock").getAsBoolean());
        assertEquals("60s", quest.get("repeat").getAsString());
        assertEquals("Guide links are not supported yet: https://example.com", FtbFixture.reason(fixture.report, "guide_page"));
    }

    @Test
    void repeatingWithoutCooldownRepeatsAfterASecond() {
        assertEquals("1s", convert(quest(1, "can_repeat: true")).get("repeat").getAsString());
        assertTrue(FtbFixture.reported(fixture.report, ImportReport.Severity.INFO, "quest " + Q + "1", "can_repeat"));
    }

    @Test
    void chapterBehaviourDefaultsAreOverriddenExplicitly() {
        JsonObject quest = convert(1, ", require_sequential_tasks: true, progression_mode: \"flexible\", default_repeatable_quest: true",
                quest(1, "require_sequential_tasks: false, progression_mode: \"linear\", can_repeat: false"));
        assertEquals("any", quest.get("objectives_order").getAsString());
        assertFalse(quest.get("progress_before_unlock").getAsBoolean());
        assertFalse(quest.has("repeat"));
    }

    @Test
    void exclusiveGroupsAreWritten() {
        fixture.chapter("c", "{ id: \"00000000000000C1\", quests: [" + quest(1, "") + "] }");
        FtbFixture.Parts parts = fixture.parts();
        FtbIndex.QuestRef ref = parts.index().questsByHex.get(Q + 1);
        ref.exclusiveGroup = "c_path";
        JsonObject quest = parts.quests().convert(ref, FtbChapterDefaults.of(ref.chapter, parts.conversion()));
        assertEquals("c_path", quest.get("exclusive_group").getAsString());
    }
}
