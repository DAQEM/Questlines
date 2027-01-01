package com.daqem.questlines.importer.ftb;

import com.daqem.questlines.importer.ImportIdMap;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FtbIdAssignerTest {

    @Test
    void categoriesAreNamedAfterTheirTitlesWithoutClashes() {
        FtbConversion conversion = new FtbFixture()
                .group("{ id: \"00000000000000A1\", title: \"The Nether\" }")
                .group("{ id: \"00000000000000A2\", title: \"The &cNether\" }")
                .group("{ id: \"00000000000000A3\" }")
                .assigned();
        assertEquals("the_nether", conversion.index().groups.get("00000000000000A1").id());
        assertEquals("the_nether_2", conversion.index().groups.get("00000000000000A2").id(), "formatting is ignored and clashes numbered");
        assertEquals("group", conversion.index().groups.get("00000000000000A3").id(), "no title falls back to 'group'");
        assertEquals("pack:the_nether", conversion.ids().categories.get("00000000000000A1"));
    }

    @Test
    void questlinesUseFileNamesThenTitlesAndAvoidReservedFolders() {
        FtbConversion conversion = new FtbFixture()
                .chapter("Getting Started", "{ id: \"00000000000000C1\" }")
                .chapter("book", "{ id: \"00000000000000C2\" }")
                .chapter("!!!", "{ id: \"00000000000000C3\", title: \"Deep Dark\" }")
                .chapter("getting-started", "{ id: \"00000000000000C4\" }")
                .assigned();
        FtbIndex index = conversion.index();
        assertEquals("getting_started", index.chaptersByHex.get("00000000000000C1").line);
        assertEquals("book_chapter", index.chaptersByHex.get("00000000000000C2").line);
        assertEquals("deep_dark", index.chaptersByHex.get("00000000000000C3").line);
        assertEquals("getting_started_2", index.chaptersByHex.get("00000000000000C4").line);
        assertEquals("pack:deep_dark", conversion.ids().questlines.get("00000000000000C3"));
    }

    @Test
    void questsUseTitlesThenTheirFirstTask() {
        FtbFixture fixture = new FtbFixture()
                .chapter("c", """
                        { id: "00000000000000C1", quests: [
                          { id: "0000000000000E01" }
                          { id: "0000000000000E02", tasks: [{ type: "item", item: "minecraft:oak_log" }] }
                          { id: "0000000000000E03", tasks: [{ type: "ftbquests:kill", entity: "minecraft:zombie" }] }
                          { id: "0000000000000E04" }
                          { id: "0000000000000E05" }
                        ] }""")
                .lang("en_us", "quest.0000000000000E04.title", "Punch a Tree")
                .lang("en_us", "quest.0000000000000E05.title", "Punch a Tree!");
        FtbConversion conversion = fixture.assigned();
        FtbIndex index = conversion.index();
        assertEquals("quest", index.questsByHex.get("0000000000000E01").name);
        assertEquals("oak_log", index.questsByHex.get("0000000000000E02").name);
        assertEquals("kill_zombie", index.questsByHex.get("0000000000000E03").name);
        assertEquals("punch_a_tree", index.questsByHex.get("0000000000000E04").name);
        assertEquals("punch_a_tree_2", index.questsByHex.get("0000000000000E05").name);
        assertEquals("pack:c/punch_a_tree", conversion.ids().quests.get("0000000000000E04"));
    }

    @Test
    void questNamesOnlyClashWithinTheirQuestline() {
        FtbIndex index = new FtbFixture()
                .chapter("a", "{ id: \"00000000000000C1\", quests: [{ id: \"0000000000000E01\", title: \"Same\" }] }")
                .chapter("b", "{ id: \"00000000000000C2\", quests: [{ id: \"0000000000000E02\", title: \"Same\" }] }")
                .assigned().index();
        assertEquals("same", index.questsByHex.get("0000000000000E01").name);
        assertEquals("same", index.questsByHex.get("0000000000000E02").name);
    }

    @Test
    void tablesUseFileNamesUnlessTheNameIsTheirHexId() {
        FtbConversion conversion = new FtbFixture()
                .table("Common Loot", "{ id: \"00000000000000D1\" }")
                .table("00000000000000d2", "{ id: \"00000000000000D2\", title: \"Rare Loot\" }")
                .table("00000000000000d3", "{ id: \"00000000000000D3\" }")
                .assigned();
        assertEquals("common_loot", conversion.index().tablesByHex.get("00000000000000D1").id);
        assertEquals("rare_loot", conversion.index().tablesByHex.get("00000000000000D2").id);
        assertEquals("table", conversion.index().tablesByHex.get("00000000000000D3").id);
        assertEquals("pack:rare_loot", conversion.ids().rewardTables.get("00000000000000D2"));
    }

    @Test
    void idsOfAnEarlierImportWinOverNewNames() {
        ImportIdMap previous = new ImportIdMap(FtbQuestsImporter.ID, "pack");
        previous.categories.put("00000000000000A1", "pack:old_group");
        previous.questlines.put("00000000000000C1", "pack:old_line");
        previous.quests.put("0000000000000E01", "pack:old_line/old_quest");
        previous.rewardTables.put("00000000000000D1", "pack:reward_tables/old_table");
        FtbFixture fixture = new FtbFixture()
                .chapter("renamed", "{ id: \"00000000000000C1\", quests: [{ id: \"0000000000000E01\", title: \"New Title\" }] }")
                // Would take the old name if previous ids were not reserved first.
                .chapter("old_line", "{ id: \"00000000000000C2\", quests: [{ id: \"0000000000000E02\", title: \"Old Quest\" }] }")
                .table("new_table", "{ id: \"00000000000000D1\" }")
                .group("{ id: \"00000000000000A1\", title: \"New Group Title\" }");
        fixture.previous = previous;
        FtbIndex index = fixture.assigned().index();
        assertEquals("old_line", index.chaptersByHex.get("00000000000000C1").line);
        assertEquals("old_line_2", index.chaptersByHex.get("00000000000000C2").line);
        assertEquals("old_quest", index.questsByHex.get("0000000000000E01").name);
        assertTrue(index.questsByHex.get("0000000000000E01").aliases.isEmpty());
        assertEquals("old_table", index.tablesByHex.get("00000000000000D1").id);
        assertEquals("old_group", index.groups.get("00000000000000A1").id(), "category ids are kept like the others");
    }

    @Test
    void idsOfAnotherNamespaceOrAMovedQuestAreNotReused() {
        ImportIdMap previous = new ImportIdMap(FtbQuestsImporter.ID, "pack");
        previous.questlines.put("00000000000000C1", "other:old_line");
        previous.questlines.put("00000000000000C2", "pack:lang");
        previous.quests.put("0000000000000E01", "pack:elsewhere/old_quest");
        FtbFixture fixture = new FtbFixture()
                .chapter("first", "{ id: \"00000000000000C1\", quests: [{ id: \"0000000000000E01\", title: \"Moved\" }] }")
                .chapter("second", "{ id: \"00000000000000C2\" }");
        fixture.previous = previous;
        FtbIndex index = fixture.assigned().index();
        assertEquals("first", index.chaptersByHex.get("00000000000000C1").line, "other namespaces are ignored");
        assertEquals("second", index.chaptersByHex.get("00000000000000C2").line, "reserved folder names are not reused");
        FtbIndex.QuestRef moved = index.questsByHex.get("0000000000000E01");
        assertEquals("moved", moved.name);
        assertEquals(List.of("elsewhere/old_quest"), moved.aliases, "a quest that changed chapters keeps its old id as an alias");
    }
}
