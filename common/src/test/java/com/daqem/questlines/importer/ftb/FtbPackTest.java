package com.daqem.questlines.importer.ftb;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class FtbPackTest {

    @TempDir
    Path folder;

    private void write(String path, String content) throws IOException {
        Path file = folder.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }

    @Test
    void missingFolderFails() {
        IOException error = assertThrows(IOException.class, () -> FtbPack.load(folder.resolve("nope")));
        assertTrue(error.getMessage().startsWith("No FTB Quests book at "));
    }

    @Test
    void emptyFolderIsAnEmptyPack() throws IOException {
        FtbPack pack = FtbPack.load(folder);
        assertTrue(pack.data.isEmpty());
        assertTrue(pack.groups.isEmpty());
        assertTrue(pack.chapters.isEmpty());
        assertTrue(pack.tables.isEmpty());
        assertTrue(pack.lang.isEmpty());
        assertTrue(pack.errors.isEmpty());
    }

    @Test
    void readsDataGroupsChaptersAndTables() throws IOException {
        write("data.snbt", "{ default_quest_shape: \"square\" }");
        write("chapter_groups.snbt", "{ chapter_groups: [{ id: \"00000000000000A1\" }, { id: \"00000000000000A2\" }] }");
        write("chapters/zeta.snbt", "{ id: \"00000000000000C1\", order_index: 0 }");
        write("chapters/alpha.snbt", "{ id: \"00000000000000C2\", order_index: 1 }");
        write("chapters/beta.snbt", "{ id: \"00000000000000C3\", order_index: 0 }");
        write("chapters/notes.txt", "ignored");
        write("reward_tables/loot.snbt", "{ id: \"00000000000000D1\" }");

        FtbPack pack = FtbPack.load(folder);
        assertEquals("square", pack.data.get("default_quest_shape").getAsString());
        assertEquals(2, pack.groups.size());
        // Sorted by order_index, then file name.
        assertEquals(List.of("beta", "zeta", "alpha"), pack.chapters.stream().map(FtbPack.File::name).toList());
        assertEquals("00000000000000C3", pack.chapters.getFirst().nbt().get("id").getAsString());
        assertEquals(List.of("loot"), pack.tables.stream().map(FtbPack.File::name).toList());
    }

    @Test
    void langFilesAndLangFoldersAreMergedWithNormalizedKeys() throws IOException {
        write("lang/en_us.snbt", "{ \"quest.1a2b.title\": \"Hello\" }");
        write("lang/DE_DE/chapters/one.snbt", "{ \"quest.1a2b.title\": \"Hallo\" }");
        write("lang/DE_DE/more.snbt", "{ \"chapter.c1.title\": \"Kapitel\" }");
        write("lang/bad-name.snbt", "{ \"quest.1a2b.title\": \"skipped\" }");

        FtbPack pack = FtbPack.load(folder);
        assertEquals(List.of("de_de", "en_us"), List.copyOf(pack.lang.keySet()));
        assertEquals("Hello", pack.lang.get("en_us").get("quest.0000000000001A2B.title").getAsString());
        assertEquals("Hallo", pack.lang.get("de_de").get("quest.0000000000001A2B.title").getAsString());
        assertEquals("Kapitel", pack.lang.get("de_de").get("chapter.00000000000000C1.title").getAsString());
    }

    @Test
    void unreadableFilesAreListedAndSkipped() throws IOException {
        write("data.snbt", "{ broken");
        write("chapters/good.snbt", "{ id: \"00000000000000C1\" }");
        write("chapters/bad.snbt", "not snbt");
        write("lang/en_us.snbt", "[");

        FtbPack pack = FtbPack.load(folder);
        assertTrue(pack.data.isEmpty(), "a broken data.snbt leaves the defaults");
        assertEquals(List.of("good"), pack.chapters.stream().map(FtbPack.File::name).toList());
        assertTrue(pack.lang.isEmpty());
        assertEquals(3, pack.errors.size(), pack.errors.toString());
        assertTrue(pack.errors.stream().anyMatch(error -> error.startsWith("bad.snbt: ")));
        assertTrue(pack.errors.stream().anyMatch(error -> error.startsWith("data.snbt: ")));
    }

    @Test
    void normalizeKeyOnlyTouchesThreePartKeysWithAnId() {
        assertEquals("quest.0000000000001A2B.title", FtbPack.normalizeKey("quest.1a2b.title"));
        assertEquals("quest.0000000000001A2B.title", FtbPack.normalizeKey("quest.0000000000001a2b.title"));
        assertEquals("quest.zz.title", FtbPack.normalizeKey("quest.zz.title"));
        assertEquals("file.title", FtbPack.normalizeKey("file.title"));
        assertEquals("a.1a2b.b.c", FtbPack.normalizeKey("a.1a2b.b.c"));
    }
}
