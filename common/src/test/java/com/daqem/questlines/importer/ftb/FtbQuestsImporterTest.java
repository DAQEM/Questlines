package com.daqem.questlines.importer.ftb;

import com.daqem.questlines.importer.ImportIdMap;
import com.daqem.questlines.importer.ImportOptions;
import com.daqem.questlines.importer.ImportReport;
import com.daqem.questlines.importer.ImportResult;
import com.daqem.questlines.importer.ImportValidator;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

class FtbQuestsImporterTest {

    @TempDir
    Path temp;

    private static Path fixture(String path) throws URISyntaxException {
        return Path.of(Objects.requireNonNull(FtbQuestsImporterTest.class.getResource("/ftbquests/" + path)).toURI());
    }

    private static ImportResult convert(ImportOptions options) throws Exception {
        return new FtbQuestsImporter().convert(fixture("quests"), options);
    }

    private static JsonObject doc(ImportResult result, String path) {
        JsonObject document = result.documents().get(Identifier.fromNamespaceAndPath("ftbquests", path));
        assertNotNull(document, "missing document " + path + " in " + result.documents().keySet());
        return document;
    }

    private static JsonObject objective(JsonObject quest, String id) {
        for (JsonElement element : quest.getAsJsonArray("objectives")) {
            if (element.getAsJsonObject().get("id").getAsString().equals(id)) {
                return element.getAsJsonObject();
            }
        }
        throw new AssertionError("No objective " + id + " in " + quest);
    }

    private static JsonObject reward(JsonObject quest, String type) {
        for (JsonElement element : quest.getAsJsonArray("rewards")) {
            if (element.getAsJsonObject().get("type").getAsString().equals(type)) {
                return element.getAsJsonObject();
            }
        }
        throw new AssertionError("No reward " + type + " in " + quest);
    }

    private static boolean reported(ImportReport report, ImportReport.Severity severity, String source, String what) {
        return report.entries().stream().anyMatch(entry -> entry.severity() == severity
                && entry.sourceId().equals(source) && entry.what().contains(what));
    }

    @Test
    void chaptersGroupsAndBookDefaults() throws Exception {
        ImportResult result = convert(new ImportOptions("ftbquests"));
        JsonObject book = doc(result, "book");
        JsonObject category = book.getAsJsonArray("categories").get(0).getAsJsonObject();
        assertEquals("dimensions", category.get("id").getAsString());
        assertEquals("Dimensions", category.get("title").getAsString());
        assertEquals("team", book.getAsJsonObject("defaults").get("scope").getAsString());

        JsonObject start = doc(result, "getting_started/_questline");
        assertEquals("Getting Started", start.get("title").getAsString());
        assertEquals("Your first steps", start.get("description").getAsString());
        assertEquals("minecraft:oak_sapling", start.get("icon").getAsString());
        assertEquals("punch_a_tree", start.get("focus").getAsString());
        assertFalse(start.has("category"));

        JsonObject nether = doc(result, "the_nether/_questline");
        assertEquals("dimensions", nether.get("category").getAsString());
        assertEquals(1, nether.get("order").getAsInt());
        assertEquals("diamond", nether.getAsJsonObject("defaults").get("shape").getAsString());
    }

    @Test
    void questLayoutTextAndRequirements() throws Exception {
        ImportResult result = convert(new ImportOptions("ftbquests"));
        JsonObject tree = doc(result, "getting_started/punch_a_tree");
        assertEquals("Punch a Tree", tree.get("title").getAsString());
        assertEquals("Every journey starts with wood", tree.get("subtitle").getAsString());
        assertEquals("square", tree.get("shape").getAsString());
        assertEquals(1.5, tree.get("size").getAsDouble());
        assertEquals(0, tree.getAsJsonArray("position").get(0).getAsInt());
        JsonArray description = tree.getAsJsonArray("description");
        assertEquals("Find a tree and **punch** it.", description.get(0).getAsString());
        assertTrue(description.get(2).isJsonObject(), "colored line becomes a component");
        assertEquals("---", description.get(3).getAsString());
        assertEquals("Second page.", description.get(4).getAsString());

        JsonObject lucky = doc(result, "getting_started/lucky_draw");
        assertEquals(List.of("punch_a_tree", "zombie_trouble"), strings(lucky.getAsJsonArray("requires")));
        assertEquals("any", lucky.get("requirement_mode").getAsString());
        assertEquals("requirements_visible", lucky.get("visibility").getAsString());
        assertEquals(0.5, lucky.getAsJsonArray("position").get(1).getAsDouble());

        JsonObject jack = doc(result, "getting_started/jack_of_all_trades");
        assertEquals("completed", jack.get("visibility").getAsString());
        assertFalse(jack.has("requirement_mode"), "min_required equal to the requirement count is the default");

        JsonObject water = doc(result, "getting_started/water_works");
        assertTrue(water.get("optional").getAsBoolean());
        assertEquals("600s", water.get("repeat").getAsString());
        assertEquals("hexagon", water.get("shape").getAsString());

        JsonObject portal = doc(result, "the_nether/build_a_portal");
        assertEquals(List.of("getting_started/jack_of_all_trades", "@getting_started"), strings(portal.getAsJsonArray("requires")));
        assertEquals("minecraft:flint_and_steel", portal.get("icon").getAsString());
        assertEquals("ftbquests.fixture.portal_hint",
                portal.getAsJsonArray("description").get(0).getAsJsonObject().get("translate").getAsString());
        assertFalse(portal.has("shape"), "inherits the chapter default");

        // A quest without a title is named after its first task.
        assertFalse(doc(result, "the_nether/blaze_rod").has("title"));
    }

    @Test
    void tasksBecomeObjectives() throws Exception {
        ImportResult result = convert(new ImportOptions("ftbquests"));
        JsonObject log = objective(doc(result, "getting_started/punch_a_tree"), "oak_log");
        assertEquals("have_item", log.get("type").getAsString());
        assertEquals("minecraft:oak_log", log.get("item").getAsString());
        assertEquals(4, log.get("count").getAsInt());

        JsonObject zombie = objective(doc(result, "getting_started/zombie_trouble"), "kill_zombie");
        assertEquals("kill", zombie.get("type").getAsString());
        assertEquals("minecraft:zombie", zombie.get("entity").getAsString());
        assertEquals(3, zombie.get("count").getAsInt());

        JsonObject check = objective(doc(result, "getting_started/lucky_draw"), "check");
        assertEquals("checkmark", check.get("type").getAsString());
        assertEquals("Read the rules", check.get("title").getAsString());

        JsonObject water = doc(result, "getting_started/water_works");
        assertEquals("submit_item", objective(water, "cobblestone").get("type").getAsString());
        // Fluid tasks: the older form (fluid id with amount next to it) and the 1.21 fluid stack.
        JsonObject waterTask = objective(water, "water");
        assertEquals("submit_fluid", waterTask.get("type").getAsString());
        assertEquals("minecraft:water", waterTask.get("fluid").getAsString());
        assertEquals(1000, waterTask.get("amount").getAsInt());
        JsonObject lava = objective(water, "lava");
        assertEquals("submit_fluid", lava.get("type").getAsString());
        assertEquals("minecraft:lava", lava.get("fluid").getAsString());
        assertEquals(250, lava.get("amount").getAsInt());
        assertEquals(new ImportIdMap.ObjectiveRef("ftbquests:getting_started/water_works", "lava", 250),
                result.ids().objectives.get("2A00000000000013"));

        JsonObject jack = doc(result, "getting_started/jack_of_all_trades");
        assertEquals("minecraft:story/mine_stone", objective(jack, "mine_stone").get("advancement").getAsString());
        JsonObject xp = objective(jack, "xp");
        assertEquals("submit_xp", xp.get("type").getAsString());
        assertTrue(xp.get("levels").getAsBoolean());
        assertEquals(5, xp.get("count").getAsInt());
        assertEquals("minecraft:the_nether", objective(jack, "visit_the_nether").get("dimension").getAsString());
        assertEquals("#minecraft:is_forest", objective(jack, "biome_is_forest").get("biome").getAsString());
        assertEquals("minecraft:mineshaft", objective(jack, "find_mineshaft").get("structure").getAsString());
        JsonObject area = objective(jack, "location");
        assertEquals("in_area", area.get("type").getAsString());
        assertEquals(List.of("10", "60", "-5"), strings(area.getAsJsonArray("min")));
        assertEquals(List.of("13", "64", "-2"), strings(area.getAsJsonArray("max")));
        JsonObject stat = objective(jack, "jump");
        assertEquals("stat", stat.get("type").getAsString());
        assertEquals("minecraft:jump", stat.get("stat").getAsString());
        assertEquals(10, stat.get("count").getAsInt());
        assertEquals("iron_age", objective(jack, "stage_iron_age").get("stage").getAsString());
        assertTrue(reported(result.report(), ImportReport.Severity.APPROXIMATED, "task 2A0000000000000D", "stage"));
        assertEquals(5, objective(jack, "custom").get("count").getAsInt());
        assertEquals("custom", objective(jack, "observe").get("type").getAsString());
        assertEquals("#minecraft:skeletons", objective(jack, "kill_skeletons").get("entity").getAsString());
    }

    @Test
    void rewardsAndRewardTables() throws Exception {
        ImportResult result = convert(new ImportOptions("ftbquests"));
        JsonObject tree = doc(result, "getting_started/punch_a_tree");
        assertEquals(50, reward(tree, "xp").get("amount").getAsInt());
        JsonObject bread = reward(tree, "item");
        assertEquals("minecraft:bread", bread.get("item").getAsString());
        assertEquals(2, bread.get("count").getAsInt());
        assertEquals("Snack", bread.get("title").getAsString());

        assertEquals("say {player} cleared the zombies at ~ ~ ~",
                reward(doc(result, "getting_started/zombie_trouble"), "command").get("command").getAsString());

        JsonObject random = reward(doc(result, "getting_started/lucky_draw"), "random");
        assertEquals("common_loot", random.get("table").getAsString());
        JsonObject table = doc(result, "reward_tables/common_loot");
        assertEquals("Common Loot", table.get("title").getAsString());
        JsonArray entries = table.getAsJsonArray("rewards");
        assertEquals(3, entries.size());
        assertEquals(4, entries.get(1).getAsJsonObject().get("weight").getAsInt());
        assertTrue(reported(result.report(), ImportReport.Severity.APPROXIMATED, "reward 6B00000000000003", "weight"));

        JsonObject jack = doc(result, "getting_started/jack_of_all_trades");
        JsonObject levels = reward(jack, "xp");
        assertTrue(levels.get("levels").getAsBoolean());
        assertEquals(2, levels.get("amount").getAsInt());
        assertEquals("minecraft:story/mine_stone", reward(jack, "advancement").get("advancement").getAsString());
        assertTrue(reward(jack, "toast").has("message"));
        assertEquals("iron_age", reward(jack, "stage").get("stage").getAsString());
        assertEquals("custom", reward(jack, "custom").get("type").getAsString());
        JsonObject loot = reward(jack, "loot_table");
        assertEquals("minecraft:chests/simple_dungeon", loot.get("loot_table").getAsString());
        assertEquals(2, loot.get("rolls").getAsInt(), "loot_size of a loot table wrapper");
        assertFalse(result.documents().containsKey(Identifier.fromNamespaceAndPath("ftbquests", "reward_tables/dungeon_loot")),
                "a table that only wraps a loot table becomes loot_table rewards");
        JsonObject choice = reward(jack, "choice");
        assertEquals(2, choice.getAsJsonArray("rewards").size());
        assertTrue(reported(result.report(), ImportReport.Severity.UNMAPPED, "reward 6A0000000000000A", "currency"));
    }

    @Test
    void lootCratesBecomeRewardCrates() throws Exception {
        ImportResult result = convert(new ImportOptions("ftbquests"));
        // A crate item reward gives crates of the table with that crate id.
        JsonObject crateItem = reward(doc(result, "getting_started/zombie_trouble"), "crate");
        assertEquals("rare_loot", crateItem.get("table").getAsString());
        assertEquals(2, crateItem.get("count").getAsInt());
        // A loot reward of a crate table hands out one crate.
        JsonObject loot = reward(doc(result, "getting_started/water_works"), "crate");
        assertEquals("rare_loot", loot.get("table").getAsString());
        assertFalse(loot.has("count"));
        // A random reward of a crate table still rolls right away.
        assertEquals("common_loot", reward(doc(result, "getting_started/lucky_draw"), "random").get("table").getAsString());

        // Mob drops: FTB weights become one chance per table.
        JsonObject common = doc(result, "reward_tables/common_loot").getAsJsonObject("crate_drops");
        assertEquals(0.0164, common.get("chance").getAsDouble(), 1e-9, "10 / (600 + 10) for monsters");
        assertFalse(common.has("only"));
        assertTrue(reported(result.report(), ImportReport.Severity.APPROXIMATED, "reward_table 4CF0000000000001", "loot_crate drops"));
        JsonObject rare = doc(result, "reward_tables/rare_loot").getAsJsonObject("crate_drops");
        assertEquals(1.0, rare.get("chance").getAsDouble());
        assertEquals("#c:bosses", rare.getAsJsonArray("only").get(0).getAsString());
        // A crate inside another table becomes a crate reward of that table.
        JsonObject rareTable = doc(result, "reward_tables/rare_loot");
        assertEquals(2, rareTable.getAsJsonArray("rewards").size());
        JsonObject nested = reward(rareTable, "crate");
        assertEquals("common_loot", nested.get("table").getAsString());
        assertFalse(reported(result.report(), ImportReport.Severity.UNMAPPED, "reward 6B00000000000005", "loot crate"));

        // Crate looks: FTB's color and glow (white is the default and left out).
        JsonObject commonLook = doc(result, "reward_tables/common_loot").getAsJsonObject("crate");
        assertEquals("#92999A", commonLook.get("color").getAsString());
        assertFalse(commonLook.has("glow"));
        assertFalse(commonLook.has("name"));
        JsonObject rareLook = rareTable.getAsJsonObject("crate");
        assertEquals("#0094FF", rareLook.get("color").getAsString());
        assertTrue(rareLook.get("glow").getAsBoolean());
        assertTrue(result.report().entries().stream().noneMatch(entry -> entry.what().equals("loot_crate")),
                "crate looks are imported, not reported");
    }

    @Test
    void nestedCratesOfLaterTablesAndCrateNames() throws Exception {
        Path pack = temp.resolve("pack");
        copy(fixture("quests"), pack);
        // A table sorted before the rare table holds rare crates, and names its own crate.
        Files.writeString(pack.resolve("reward_tables/a_bundle.snbt"), """
                {
                	id: "4CF0000000000009"
                	loot_crate: { color: 16777215, glow: false, item_name: "Bundle of Crates", string_id: "bundle" }
                	rewards: [
                		{ id: "6B00000000000009", item: { count: 3, id: "ftbquests:lootcrate", components: { "ftbquests:loot_crate": "rare" } }, type: "item" }
                	]
                }
                """);
        // A table whose crate contains itself cannot be imported that way.
        Files.writeString(pack.resolve("reward_tables/b_loop.snbt"), """
                {
                	id: "4CF000000000000A"
                	loot_crate: { string_id: "loop" }
                	rewards: [
                		{ id: "6B0000000000000A", item: { count: 1, id: "ftbquests:lootcrate", components: { "ftbquests:loot_crate": "loop" } }, type: "item" }
                		{ id: "6B0000000000000B", type: "xp", xp: 5 }
                	]
                }
                """);
        ImportResult result = new FtbQuestsImporter().convert(pack, new ImportOptions("ftbquests"));
        JsonObject bundle = doc(result, "reward_tables/a_bundle");
        JsonObject crate = reward(bundle, "crate");
        assertEquals("rare_loot", crate.get("table").getAsString());
        assertEquals(3, crate.get("count").getAsInt());
        assertEquals("Bundle of Crates", bundle.getAsJsonObject("crate").get("name").getAsString());
        assertFalse(bundle.getAsJsonObject("crate").has("color"), "white is FTB's default color");
        assertTrue(reported(result.report(), ImportReport.Severity.UNMAPPED, "reward 6B0000000000000A", "loot crate"));
        assertEquals(1, doc(result, "reward_tables/b_loop").getAsJsonArray("rewards").size());
    }

    @Test
    void crateDropsNeedDropLootCrates() throws Exception {
        Path pack = temp.resolve("pack");
        copy(fixture("quests"), pack);
        Path data = pack.resolve("data.snbt");
        Files.writeString(data, Files.readString(data).replace("drop_loot_crates: true", "drop_loot_crates: false"));
        ImportResult result = new FtbQuestsImporter().convert(pack, new ImportOptions("ftbquests"));
        assertFalse(doc(result, "reward_tables/common_loot").has("crate_drops"));
        assertEquals("rare_loot", reward(doc(result, "getting_started/zombie_trouble"), "crate").get("table").getAsString());
    }

    @Test
    void reportListsEverythingUnmapped() throws Exception {
        ImportReport report = convert(new ImportOptions("ftbquests")).report();
        assertTrue(reported(report, ImportReport.Severity.UNMAPPED, "quest 1D0C3A5B7E9F2041", "quest_desc"), "image line");
        assertTrue(reported(report, ImportReport.Severity.UNMAPPED, "chapter 0F1E2D3C4B5A6979", "images"));
        assertTrue(reported(report, ImportReport.Severity.UNMAPPED, "quest_link 7B00000000000001", "quest link"));
        assertTrue(reported(report, ImportReport.Severity.UNMAPPED, "task 2A0000000000000F", "observation"));
        assertTrue(reported(report, ImportReport.Severity.APPROXIMATED, "quest 1D0C3A5B7E9F2044", "shape"));
        assertEquals(7, report.count("quests"));
        assertEquals(2, report.count("questlines"));
        String rendered = report.render();
        assertTrue(rendered.contains("## Not imported"));
        assertTrue(rendered.contains("2A0000000000000F"));
        assertEquals(5, report.count(ImportReport.Severity.UNMAPPED), rendered);
        assertEquals(5, report.count(ImportReport.Severity.APPROXIMATED), rendered);
    }

    @Test
    void translationsBecomeLangFiles() throws Exception {
        ImportResult result = convert(new ImportOptions("ftbquests"));
        assertEquals("Schlag einen Baum", result.lang().get("de_de").get("quest.ftbquests.getting_started.punch_a_tree.title"));
        assertEquals("Erste Schritte", result.lang().get("de_de").get("questline.ftbquests.getting_started.title"));
        assertFalse(result.lang().containsKey("en_us"), "the primary locale is the inline text");
    }

    @Test
    void rewardTitlesGetTheirDerivedLangKey() throws Exception {
        ImportResult result = convert(new ImportOptions("ftbquests"));
        JsonObject quest = doc(result, "getting_started/punch_a_tree");
        assertEquals("Snack", quest.getAsJsonArray("rewards").get(1).getAsJsonObject().get("title").getAsString());
        assertEquals("Imbiss", result.lang().get("de_de").get("quest.ftbquests.getting_started.punch_a_tree.reward.1.title"));
    }

    @Test
    void nonEnglishPrimaryLocaleKeepsItsLangFile() throws Exception {
        Path pack = temp.resolve("pack");
        copy(fixture("quests"), pack);
        Path data = pack.resolve("data.snbt");
        Files.writeString(data, Files.readString(data).replace("fallback_locale: \"en_us\"", "fallback_locale: \"de_de\""));
        ImportResult result = new FtbQuestsImporter().convert(pack, new ImportOptions("ftbquests"));
        assertEquals("Schlag einen Baum", doc(result, "getting_started/punch_a_tree").get("title").getAsString());
        assertEquals("Schlag einen Baum", result.lang().get("de_de").get("quest.ftbquests.getting_started.punch_a_tree.title"));
        Map<String, String> english = result.lang().get("en_us");
        assertEquals("Punch a Tree", english.get("quest.ftbquests.getting_started.punch_a_tree.title"));
        assertTrue(english.get("quest.ftbquests.getting_started.punch_a_tree.description").contains("§lpunch"));
        assertFalse(english.containsKey("quest.ftbquests.the_nether.build_a_portal.description"), "translation key lines stay inline");
    }

    @Test
    void idsStayStableAcrossImports() throws Exception {
        ImportResult first = convert(new ImportOptions("ftbquests"));
        Path idFile = ImportIdMap.file(temp, "ftbquests", "ftbquests");
        first.ids().save(idFile);
        ImportIdMap saved = ImportIdMap.load(idFile);
        assertNotNull(saved);
        assertEquals("ftbquests:getting_started/punch_a_tree", saved.quests.get("1D0C3A5B7E9F2041"));
        assertEquals(new ImportIdMap.ObjectiveRef("ftbquests:getting_started/punch_a_tree", "oak_log", 4), saved.objectives.get("2A00000000000001"));

        // Rename the quest and the chapter file in a copy of the pack: ids must not change.
        Path pack = temp.resolve("pack");
        copy(fixture("quests"), pack);
        Path lang = pack.resolve("lang/en_us.snbt");
        Files.writeString(lang, Files.readString(lang).replace("\"Punch a Tree\"", "\"Gather Wood\""));
        Files.move(pack.resolve("chapters/getting_started.snbt"), pack.resolve("chapters/start_here.snbt"));
        ImportResult second = new FtbQuestsImporter().convert(pack, new ImportOptions("ftbquests", ImportValidator.ACCEPT_ALL, saved));
        assertEquals("Gather Wood", doc(second, "getting_started/punch_a_tree").get("title").getAsString());
        assertEquals(first.ids().quests, second.ids().quests);
        assertEquals(first.ids().objectives, second.ids().objectives);

        // Without the earlier map the new title and file name are used.
        ImportResult fresh = new FtbQuestsImporter().convert(pack, new ImportOptions("ftbquests"));
        assertEquals("ftbquests:start_here/gather_wood", fresh.ids().quests.get("1D0C3A5B7E9F2041"));
    }

    @Test
    void validatorFailuresArePlaceholdersAndReported() throws Exception {
        ImportValidator noZombies = new ImportValidator() {
            @Override
            public @Nullable String objective(JsonObject objective) {
                return objective.toString().contains("minecraft:zombie") ? "Unknown entity" : null;
            }

            @Override
            public @Nullable String reward(JsonObject reward) {
                return reward.toString().contains("minecraft:bread") ? "Unknown item" : null;
            }

            @Override
            public @Nullable String item(JsonElement item) {
                return item.toString().contains("flint_and_steel") ? "Unknown item" : null;
            }
        };
        ImportResult result = convert(new ImportOptions("ftbquests", noZombies, null));
        JsonObject zombie = objective(doc(result, "getting_started/zombie_trouble"), "kill_zombie");
        assertEquals("custom", zombie.get("type").getAsString());
        assertTrue(reported(result.report(), ImportReport.Severity.UNMAPPED, "task 2A00000000000002", "kill"));
        assertEquals(1, doc(result, "getting_started/punch_a_tree").getAsJsonArray("rewards").size());
        assertFalse(doc(result, "the_nether/build_a_portal").has("icon"));
    }

    @Test
    void missingFolderFails() {
        assertThrows(IOException.class, () -> new FtbQuestsImporter().convert(temp.resolve("nothing"), new ImportOptions("ftbquests")));
    }

    @Test
    void unreadableFilesAreReported() throws Exception {
        Path pack = temp.resolve("broken");
        Files.createDirectories(pack.resolve("chapters"));
        Files.writeString(pack.resolve("chapters/bad.snbt"), "{ id: \"0F00000000000001\" quests: [ { id: ");
        Files.writeString(pack.resolve("chapters/good.snbt"), "{ id: \"0F00000000000002\", quests: [{ id: \"1000000000000001\", tasks: [{ id: \"2000000000000001\", type: \"checkmark\" }] }] }");
        ImportResult result = new FtbQuestsImporter().convert(pack, new ImportOptions("ftbquests"));
        assertTrue(result.report().entries().stream().anyMatch(entry -> entry.reason().contains("bad.snbt")));
        assertEquals("checkmark", objective(doc(result, "good/check"), "check").get("type").getAsString());
    }

    private static List<String> strings(JsonArray array) {
        return array.asList().stream().map(JsonElement::getAsString).toList();
    }

    private static void copy(Path from, Path to) throws IOException {
        try (var files = Files.walk(from)) {
            for (Path source : files.toList()) {
                Path target = to.resolve(from.relativize(source).toString());
                if (Files.isDirectory(source)) {
                    Files.createDirectories(target);
                } else {
                    Files.copy(source, target);
                }
            }
        }
    }
}
