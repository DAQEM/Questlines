package com.daqem.questlines.book.files;

import com.daqem.questlines.book.BookProblem;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.*;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class BookFilesTest {
    @TempDir Path temp;
    private final Identifier id = Identifier.parse("pack:line/a");

    @Test void overlaysAndRestore() throws Exception {
        Path root = temp.resolve("book");
        var files = new BookFiles(root);
        files.merge(id, json("{a:1,b:{c:true,d:2}}"), "pack");
        files.merge(id, json("{patch:{b:{d:null,e:3}}}"), "global");
        assertEquals(json("{a:1,b:{c:true,e:3}}"), files.documents.get(id));
        files.readOverrides();
        String backup = files.publish(Map.of());
        var next = new BookFiles(root);
        next.merge(id, new JsonObject(), "pack");
        next.readOverrides();
        assertTrue(next.documents.isEmpty());
        next.restore(backup);
        assertFalse(Files.exists(root.resolve("pack/line/a.json")));
    }

    @Test void publishesImportsAsYamlWithRawFilesInOneBackup() throws Exception {
        Path root = temp.resolve("book");
        Files.createDirectories(root.resolve("imp/lang"));
        Files.writeString(root.resolve("imp/lang/fr_fr.yaml"), "old: x\n");
        var files = new BookFiles(root);
        files.readOverrides();
        Map<String, String> raw = new LinkedHashMap<>();
        raw.put("imp/lang/en_us.yaml", "quest.imp.a.title: A\n");
        raw.put("imp/lang/fr_fr.yaml", null);
        String backup = files.publish(Map.of(Identifier.parse("imp:line/a"), json("{title:'A'}")), raw, ".yaml");
        assertTrue(Files.exists(root.resolve("imp/line/a.yaml")));
        assertEquals("quest.imp.a.title: A\n", Files.readString(root.resolve("imp/lang/en_us.yaml")));
        assertFalse(Files.exists(root.resolve("imp/lang/fr_fr.yaml")));

        var next = new BookFiles(root);
        next.readOverrides();
        assertEquals("A", next.lang.get("en_us").get("quest.imp.a.title"));
        next.restore(backup);
        assertFalse(Files.exists(root.resolve("imp/line/a.yaml")));
        assertFalse(Files.exists(root.resolve("imp/lang/en_us.yaml")));
        assertEquals("old: x\n", Files.readString(root.resolve("imp/lang/fr_fr.yaml")));
    }

    @Test void rejectsExternalEditsAndTraversal() throws Exception {
        var files = new BookFiles(temp.resolve("book"));
        files.readOverrides();
        BookFilesException traversal = assertThrows(BookFilesException.class,
                () -> files.publish(Map.of(Identifier.parse("a:../../outside"), new JsonObject())));
        assertEquals("questlines.editor.error.invalid_file", traversal.key());
        Files.writeString(temp.resolve("book/other.json"), "{}");
        BookFilesException changed = assertThrows(BookFilesException.class, () -> files.publish(Map.of(id, new JsonObject())));
        assertEquals("questlines.editor.error.changed_on_disk", changed.key());
    }

    @Test void refusesUnknownBackupsAndUnreadableBooksWithTranslatableReasons() throws Exception {
        var files = new BookFiles(temp.resolve("book"));
        files.readOverrides();
        BookFilesException unknown = assertThrows(BookFilesException.class, () -> files.restore("123-nope"));
        assertEquals("questlines.command.backup.unknown", unknown.key());
        assertEquals("Unknown backup 123-nope", unknown.getMessage());

        files.errors.add(new BookProblem(id, true, "bad yaml"));
        BookFilesException unreadable = assertThrows(BookFilesException.class, () -> files.publish(Map.of()));
        assertEquals("questlines.editor.error.unreadable", unreadable.key());
    }

    @Test void locatesProblemsInTheirFileAndLine() throws Exception {
        Path root = temp.resolve("book");
        Files.createDirectories(root.resolve("pack/line"));
        Files.writeString(root.resolve("pack/line/a.yaml"), """
                title: A
                requires:
                  - b
                  - missing
                """);
        Files.writeString(root.resolve("pack/line/c.json"), "{\n  \"title\": [\n}");
        var files = new BookFiles(root);
        files.merge(id, json("{title:'pack'}"), "pack");
        files.readOverrides();

        var located = files.locate(new BookProblem(id, true, "Requires unknown quest", "requires[1]"));
        assertEquals("config/questlines/book/pack/line/a.yaml", located.file());
        assertEquals(4, located.line());
        assertEquals("config/questlines/book/pack/line/a.yaml:4", located.location());

        var broken = files.errors.stream().filter(p -> p.source().equals(Identifier.parse("pack:line/c"))).findFirst().orElseThrow();
        assertEquals("config/questlines/book/pack/line/c.json", broken.file());
        assertEquals(3, broken.line());

        // A changed draft document keeps the file but drops the line, which no longer matches the disk.
        var draft = Map.of(id, json("{title:'changed'}"));
        var inDraft = files.locate(new BookProblem(id, true, "x", "title"), draft);
        assertEquals("config/questlines/book/pack/line/a.yaml", inDraft.location());
    }

    @Test void patchLayersPointAtThePatchedField() throws Exception {
        var files = new BookFiles(temp.resolve("book"));
        Files.createDirectories(temp.resolve("book/pack/line"));
        Files.writeString(temp.resolve("book/pack/line/a.json"), "{\"patch\": {\n  \"claim\": \"never\"\n}}");
        files.readOverrides();
        var claim = files.locate(new BookProblem(id, true, "x", "claim"));
        assertEquals("config/questlines/book/pack/line/a.json:2", claim.location());
    }

    private JsonObject json(String value) {
        return JsonParser.parseString(value).getAsJsonObject();
    }
}
