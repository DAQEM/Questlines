package com.daqem.questlines.importer.ftb;

import com.daqem.questlines.importer.ImportIdMap;
import com.daqem.questlines.importer.ImportReport;
import com.daqem.questlines.importer.ImportValidator;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FtbObjectiveConverterTest {

    private static final Identifier QUEST = Identifier.fromNamespaceAndPath("pack", "c/q");

    private final FtbFixture fixture = new FtbFixture();
    private @Nullable FtbFixture.Parts parts;

    private JsonArray objectives(String tasks, boolean consume) {
        parts = fixture.parts();
        return parts.objectives().objectives(FtbFixture.snbt("{ tasks: [" + tasks + "] }"), QUEST, consume);
    }

    private JsonObject objective(String task) {
        return objectives(task, false).get(0).getAsJsonObject();
    }

    @Test
    void taskBaseNamesDescribeTheTarget() {
        assertEquals("oak_log", base("{ type: \"item\", item: { id: \"minecraft:oak_log\" } }"));
        assertEquals("kill_zombie", base("{ type: \"kill\", entity: \"minecraft:zombie\" }"));
        assertEquals("kill_raiders", base("{ type: \"kill\", entity: \"minecraft:zombie\", entityTypeTag: \"minecraft:raiders\" }"));
        assertEquals("root", base("{ type: \"ftbquests:advancement\", advancement: \"minecraft:story/root\" }"));
        assertEquals("visit_the_nether", base("{ type: \"dimension\", dimension: \"minecraft:the_nether\" }"));
        assertEquals("biome_plains", base("{ type: \"biome\", biome: \"#minecraft:plains\" }"));
        assertEquals("find_village", base("{ type: \"structure\", structure: \"minecraft:village\" }"));
        assertEquals("jump", base("{ type: \"stat\", stat: \"minecraft:jump\" }"));
        assertEquals("stage_nether", base("{ type: \"gamestage\", stage: \"nether\" }"));
        assertEquals("check", base("{ type: \"checkmark\" }"));
        assertEquals("observe", base("{ type: \"observation\" }"));
        assertEquals("water", base("{ type: \"fluid\", fluid: \"minecraft:water\" }"));
        assertEquals("fluid", base("{ type: \"fluid\" }"));
        assertEquals("location", base("{ type: \"location\" }"));
    }

    private static String base(String task) {
        return FtbObjectiveConverter.taskBaseName(FtbFixture.snbt(task));
    }

    @Test
    void itemTasksHaveOrSubmitItems() {
        JsonObject have = objective("{ id: \"2A00000000000001\", type: \"item\", item: { id: \"minecraft:oak_log\" }, count: 4L }");
        assertEquals(FtbFixture.snbt("{ id: \"oak_log\", type: \"have_item\", item: \"minecraft:oak_log\", count: 4 }"), have);
        assertEquals(List.of("id", "type", "item", "count"), List.copyOf(have.keySet()), "id and type come first");
        assertEquals("submit_item", objectives("{ type: \"item\", item: \"minecraft:stone\" }", true).get(0).getAsJsonObject().get("type").getAsString());
        assertEquals("have_item", objectives("{ type: \"item\", item: \"minecraft:stone\", consume_items: false }", true)
                .get(0).getAsJsonObject().get("type").getAsString(), "the task overrides the chapter");
    }

    @Test
    void craftedItemsAreNeverConsumed() {
        JsonObject objective = objectives("{ type: \"item\", item: \"minecraft:stone\", only_from_crafting: true, consume_items: true }", false)
                .get(0).getAsJsonObject();
        assertEquals("have_item", objective.get("type").getAsString());
        assertTrue(objective.get("only_from_crafting").getAsBoolean());
        assertEquals("Crafted-only item tasks cannot consume items; the items are kept", FtbFixture.reason(fixture.report, "consume_items"));
    }

    @Test
    void itemComponentsAreMatchedWhenAsked() {
        String item = "item: { id: \"minecraft:stone\", components: { \"minecraft:rarity\": \"rare\" } }";
        assertFalse(objective("{ type: \"item\", " + item + " }").has("components"));
        assertTrue(objective("{ type: \"item\", match_components: \"fuzzy\", " + item + " }").has("components"));
        assertTrue(objective("{ type: \"item\", match_components: \"strict\", task_screen_only: true, " + item + " }").has("components"));
        assertEquals("Strict component matching became a partial match of the listed components", FtbFixture.reason(fixture.report, "match_components"));
        assertEquals("Task screens are not supported; items can be handed in directly", FtbFixture.reason(fixture.report, "task_screen_only"));
    }

    @Test
    void killAdvancementXpAndStatTasks() {
        assertEquals(FtbFixture.snbt("{ id: \"kill_raiders\", type: \"kill\", entity: \"#minecraft:raiders\", count: 3 }"),
                objective("{ type: \"kill\", entityTypeTag: \"minecraft:raiders\", value: 3L }"));
        assertEquals("minecraft:zombie", objective("{ type: \"kill\", custom_name: \"Bob\" }").get("entity").getAsString());
        assertEquals("Kill filters on name or NBT are not imported; any minecraft:zombie counts", FtbFixture.reason(fixture.report, "custom_name/nbt_filter"));

        JsonObject advancement = objective("{ type: \"advancement\", advancement: \"minecraft:story/root\", criterion: \"x\" }");
        assertEquals("have_advancement", advancement.get("type").getAsString());
        assertEquals("Needs the whole advancement, not only criterion 'x'", FtbFixture.reason(fixture.report, "criterion"));

        assertEquals(FtbFixture.snbt("{ id: \"xp\", type: \"submit_xp\", levels: true, count: 5 }"), objective("{ type: \"xp\", value: 5L }"));
        assertFalse(objective("{ type: \"xp\", points: true }").has("levels"));
        assertEquals(FtbFixture.snbt("{ id: \"jump\", type: \"stat\", stat: \"minecraft:jump\", count: 1 }"), objective("{ type: \"stat\", stat: \"minecraft:jump\" }"));
    }

    @Test
    void placeTasksUseFtbDefaults() {
        assertEquals("minecraft:the_nether", objective("{ type: \"dimension\" }").get("dimension").getAsString());
        assertEquals("in_dimension", objective("{ type: \"dimension\" }").get("type").getAsString());
        assertEquals("minecraft:plains", objective("{ type: \"biome\" }").get("biome").getAsString());
        assertEquals("minecraft:desert", objective("{ type: \"biome\", biome: \"minecraft:desert\" }").get("biome").getAsString());
        assertEquals("in_structure", objective("{ type: \"structure\" }").get("type").getAsString());
        assertEquals("minecraft:mineshaft", objective("{ type: \"structure\" }").get("structure").getAsString());
    }

    @Test
    void locationTasksBecomeAreas() {
        JsonObject area = objective("{ type: \"location\", position: [1, 2, 3], size: [4, 0, 2] }");
        assertEquals("in_area", area.get("type").getAsString());
        assertEquals("minecraft:overworld", area.get("dimension").getAsString());
        assertEquals("[1,2,3]", area.get("min").toString());
        assertEquals("[5,3,5]", area.get("max").toString(), "sizes are at least 1");
        JsonObject anywhere = objective("{ type: \"location\", position: [0, 0, 0], ignore_dimension: true, dimension: \"minecraft:the_end\" }");
        assertFalse(anywhere.has("dimension"));
        assertEquals("[1,1,1]", anywhere.get("max").toString());

        JsonObject broken = objective("{ type: \"location\" }");
        assertEquals("custom", broken.get("type").getAsString());
        assertTrue(FtbFixture.reason(fixture.report, "task location").startsWith("Location task has no position; replaced by a custom objective"));
    }

    @Test
    void stageTasks() {
        assertEquals(FtbFixture.snbt("{ id: \"stage_nether\", type: \"stage\", stage: \"nether\" }"), objective("{ type: \"gamestage\", stage: \"nether\" }"));
        assertEquals("nether", objective("{ type: \"gamestage\", stage: \"Nether\", team_stage: true }").get("stage").getAsString());
        assertEquals("Stage 'Nether' renamed to 'nether' (stages are lowercase)", FtbFixture.reason(fixture.report, "stage"));
        assertEquals("Checks the player's own and server stages, not a team stage", FtbFixture.reason(fixture.report, "team_stage"));
        assertEquals("custom", objective("{ type: \"gamestage\", stage: \"bad stage\" }").get("type").getAsString());
    }

    @Test
    void fluidTasksOfBothFormats() {
        assertEquals(FtbFixture.snbt("{ id: \"lava\", type: \"submit_fluid\", fluid: \"minecraft:lava\", amount: 250 }"),
                objective("{ type: \"fluid\", fluid: { id: \"minecraft:lava\", amount: 250L, components: { \"a:b\": 1 } } }"));
        assertEquals("Any minecraft:lava counts; fluid components are not matched", FtbFixture.reason(fixture.report, "fluid components"));
        assertEquals(1000, objective("{ type: \"fluid\", fluid: \"minecraft:water\" }").get("amount").getAsInt());
        assertEquals(500, objective("{ type: \"fluid\", fluid: \"minecraft:water\", amount: 500L }").get("amount").getAsInt());
        assertEquals("custom", objective("{ type: \"fluid\", fluid: \"minecraft:empty\" }").get("type").getAsString());
    }

    @Test
    void checkmarkAndCustomTasks() {
        assertEquals(FtbFixture.snbt("{ id: \"check\", type: \"checkmark\" }"), objective("{ type: \"checkmark\" }"));
        assertEquals(FtbFixture.snbt("{ id: \"custom\", type: \"custom\" }"), objective("{ type: \"custom\" }"));
        assertEquals(7, objective("{ type: \"custom\", max_progress: 7L }").get("count").getAsInt());
        assertTrue(FtbFixture.reported(fixture.report, ImportReport.Severity.INFO, "task ?", "task custom"));
    }

    @Test
    void unknownTasksBecomePlaceholders() {
        JsonObject placeholder = objective("{ id: \"2A00000000000009\", type: \"ftbquests:observation\", to_observe: \"minecraft:stone\" }");
        assertEquals(FtbFixture.snbt("{ id: \"observe\", type: \"custom\", title: \"FTB task: observation minecraft:stone\" }"), placeholder);
        assertEquals("Task type 'ftbquests:observation' has no Questlines counterpart; replaced by a custom objective that only commands or progress import can complete",
                FtbFixture.reason(fixture.report, "task ftbquests:observation"));
    }

    @Test
    void rejectedObjectivesBecomePlaceholders() {
        fixture.validator = new ImportValidator() {
            @Override
            public @Nullable String objective(JsonObject objective) {
                return "Unknown entity";
            }
        };
        JsonObject placeholder = objective("{ type: \"kill\", entity: \"mod:boss\", value: 2L }");
        assertEquals("custom", placeholder.get("type").getAsString());
        assertEquals("FTB task: kill mod:boss 2", placeholder.get("title").getAsString());
    }

    @Test
    void countsAboveIntRangeAreClamped() {
        assertEquals(Integer.MAX_VALUE, objective("{ type: \"stat\", stat: \"a:b\", value: 9000000000L }").get("count").getAsInt());
        assertEquals("Count 9000000000 lowered to 2147483647", FtbFixture.reason(fixture.report, "count"));
    }

    @Test
    void idsAreUniqueAndRecordedWithTheirCounts() {
        parts = fixture.parts();
        JsonArray objectives = parts.objectives().objectives(FtbFixture.snbt("""
                { tasks: [
                  { id: "2A00000000000001", type: "checkmark" }
                  { id: "2A00000000000002", type: "checkmark" }
                  { id: "2A00000000000003", type: "fluid", fluid: "minecraft:water", amount: 300L }
                ] }"""), QUEST, false);
        assertEquals("check", objectives.get(0).getAsJsonObject().get("id").getAsString());
        assertEquals("check_2", objectives.get(1).getAsJsonObject().get("id").getAsString());
        ImportIdMap ids = parts.conversion().ids();
        assertEquals(new ImportIdMap.ObjectiveRef("pack:c/q", "check_2", 1), ids.objectives.get("2A00000000000002"));
        assertEquals(new ImportIdMap.ObjectiveRef("pack:c/q", "water", 300), ids.objectives.get("2A00000000000003"), "fluid amounts are counts");
        assertEquals(3, fixture.report.count("objectives"));
    }

    @Test
    void earlierObjectiveIdsOfTheSameQuestAreKept() {
        ImportIdMap previous = new ImportIdMap(FtbQuestsImporter.ID, "pack");
        previous.objectives.put("2A00000000000002", new ImportIdMap.ObjectiveRef("pack:c/q", "check", 1));
        previous.objectives.put("2A00000000000003", new ImportIdMap.ObjectiveRef("pack:other/q", "kept_elsewhere", 1));
        fixture.previous = previous;
        JsonArray objectives = objectives("""
                { id: "2A00000000000001", type: "checkmark" }
                { id: "2A00000000000002", type: "checkmark" }
                { id: "2A00000000000003", type: "checkmark" }""", false);
        assertEquals("check_2", objectives.get(0).getAsJsonObject().get("id").getAsString());
        assertEquals("check", objectives.get(1).getAsJsonObject().get("id").getAsString());
        assertEquals("check_3", objectives.get(2).getAsJsonObject().get("id").getAsString(), "ids of other quests are not reused");
    }

    @Test
    void titlesIconsAndOptionalTasks() {
        fixture.lang("en_us", "task.2A00000000000001.title", "Chop");
        JsonObject objective = objective("{ id: \"2A00000000000001\", type: \"checkmark\", icon: \"minecraft:oak_log\", optional_task: true }");
        assertEquals("Chop", objective.get("title").getAsString());
        assertEquals("minecraft:oak_log", objective.get("icon").getAsString());
        assertTrue(objective.get("optional").getAsBoolean());
        assertFalse(objective("{ type: \"checkmark\", title: \"No id\" }").has("title"), "tasks without an id have no text");
    }
}
