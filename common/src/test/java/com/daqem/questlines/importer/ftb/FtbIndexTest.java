package com.daqem.questlines.importer.ftb;

import com.daqem.questlines.importer.ImportReport;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FtbIndexTest {

    @Test
    void indexesGroupsChaptersQuestsAndTablesByHex() {
        FtbFixture fixture = new FtbFixture()
                .group("{ id: \"00000000000000A1\" }")
                .group("{ id: \"00000000000000A2\" }")
                .chapter("grouped", "{ id: \"00000000000000C1\", group: \"00000000000000A2\", quests: [{ id: \"0000000000000E01\" }] }")
                .chapter("ungrouped", "{ id: \"00000000000000C2\", quests: [{ id: \"0000000000000E02\" }, { id: \"0000000000000E03\" }] }")
                .chapter("first_group", "{ id: \"00000000000000C3\", group: \"00000000000000A1\" }")
                .table("plain", "{ id: \"00000000000000D1\" }");
        FtbIndex index = fixture.conversion().index();

        assertEquals(List.of("00000000000000A1", "00000000000000A2"), List.copyOf(index.groups.keySet()));
        assertEquals(0, index.groups.get("00000000000000A1").order());
        assertEquals(1, index.groups.get("00000000000000A2").order());
        assertEquals("", index.groups.get("00000000000000A1").id(), "ids are assigned later");
        // Chapters without a group come first, then each group in file order.
        assertEquals(List.of("ungrouped", "first_group", "grouped"), index.chapters.stream().map(c -> c.file.name()).toList());
        assertEquals("00000000000000A2", index.chaptersByHex.get("00000000000000C1").group);
        assertNull(index.chaptersByHex.get("00000000000000C2").group);

        FtbIndex.QuestRef quest = index.questsByHex.get("0000000000000E03");
        assertSame(index.chaptersByHex.get("00000000000000C2"), quest.chapter);
        assertEquals(2, quest.chapter.quests.size());
        assertTrue(index.tablesByHex.containsKey("00000000000000D1"));
        assertTrue(index.cratesById.isEmpty());
        assertTrue(fixture.report.entries().isEmpty());
    }

    @Test
    void chaptersOfAnUnknownGroupHaveNoGroup() {
        FtbIndex index = new FtbFixture()
                .chapter("c", "{ id: \"00000000000000C1\", group: \"00000000000000FF\" }")
                .conversion().index();
        assertNull(index.chapters.getFirst().group);
    }

    @Test
    void objectsWithoutValidIdsAreReported() {
        FtbFixture fixture = new FtbFixture()
                .group("{ id: \"0\" }")
                .chapter("no_id", "{ }")
                .chapter("c", "{ id: \"00000000000000C1\", quests: [{ id: \"nope\" }, { id: \"0000000000000E01\" }] }")
                .table("t", "{ id: \"\" }");
        FtbIndex index = fixture.conversion().index();
        assertTrue(index.groups.isEmpty());
        assertEquals(1, index.chapters.size());
        assertEquals(1, index.questsByHex.size());
        assertTrue(index.tablesByHex.isEmpty());
        ImportReport report = fixture.report;
        assertEquals(4, report.count(ImportReport.Severity.UNMAPPED));
        assertTrue(FtbFixture.reported(report, ImportReport.Severity.UNMAPPED, "chapter group", "chapter group"));
        assertTrue(FtbFixture.reported(report, ImportReport.Severity.UNMAPPED, "chapter no_id", "chapter"));
        assertTrue(FtbFixture.reported(report, ImportReport.Severity.UNMAPPED, "chapter 00000000000000C1", "quest"));
        assertTrue(FtbFixture.reported(report, ImportReport.Severity.UNMAPPED, "reward table t", "reward table"));
    }

    @Test
    void crateTablesAreFoundByStringIdAndByTableId() {
        FtbIndex index = new FtbFixture()
                .table("named", "{ id: \"00000000000000D1\", loot_crate: { string_id: \"rare\" } }")
                .table("unnamed", "{ id: \"00000000000000D2\", loot_crate: { string_id: \"\" } }")
                .table("no_crate", "{ id: \"00000000000000D3\" }")
                .conversion().index();
        FtbIndex.Table named = index.tablesByHex.get("00000000000000D1");
        FtbIndex.Table unnamed = index.tablesByHex.get("00000000000000D2");
        assertSame(named, index.cratesById.get("rare"));
        assertSame(named, index.cratesById.get("00000000000000D1"));
        assertSame(unnamed, index.cratesById.get("00000000000000D2"));
        assertFalse(index.cratesById.containsKey("00000000000000D3"));
        assertEquals(3, index.cratesById.size());
    }

    @Test
    void dependentsOfFindsQuestsInEveryChapter() {
        FtbIndex index = new FtbFixture()
                .chapter("a", """
                        { id: "00000000000000C1", quests: [
                          { id: "0000000000000E01" }
                          { id: "0000000000000E02", dependencies: ["0000000000000E01"] }
                        ] }""")
                .chapter("b", """
                        { id: "00000000000000C2", quests: [
                          { id: "0000000000000E03", dependencies: ["e01", "0000000000000E02"] }
                          { id: "0000000000000E04", dependencies: "0000000000000E02" }
                        ] }""")
                .conversion().index();
        List<String> dependents = index.dependentsOf(index.questsByHex.get("0000000000000E01")).stream().map(q -> q.hex).toList();
        assertEquals(List.of("0000000000000E02", "0000000000000E03"), dependents);
        assertEquals(List.of("0000000000000E03", "0000000000000E04"),
                index.dependentsOf(index.questsByHex.get("0000000000000E02")).stream().map(q -> q.hex).toList());
        assertTrue(index.dependentsOf(index.questsByHex.get("0000000000000E04")).isEmpty());
    }

    @Test
    void questIdsCombineChapterLineAndName() {
        FtbIndex index = new FtbFixture().chapter("c", "{ id: \"00000000000000C1\", quests: [{ id: \"0000000000000E01\" }] }")
                .conversion().index();
        FtbIndex.QuestRef quest = index.questsByHex.get("0000000000000E01");
        quest.chapter.line = "start";
        quest.name = "first";
        assertEquals("ns:start/first", quest.id("ns").toString());
        assertSame(quest.chapter.file.nbt(), quest.chapter.nbt());
    }
}
