package com.daqem.questlines.importer;

import com.daqem.questlines.importer.ftb.FtbQuestsImporter;
import net.minecraft.server.MinecraftServer;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** {@link BookImporters} and the defaults of {@link BookImporter}. */
class BookImportersTest {

    /** A book-only importer that relies on every default. */
    private record Minimal(String id) implements BookImporter {
        @Override
        public String displayName() {
            return "Minimal";
        }

        @Override
        public Path defaultSource(MinecraftServer server) {
            return Path.of("minimal");
        }

        @Override
        public ImportResult convert(Path source, ImportOptions options) {
            return new ImportResult(Map.of(), Map.of(), new ImportIdMap(id, options.namespace()), new ImportReport("minimal"));
        }
    }

    @Test
    void ftbQuestsIsRegisteredOutOfTheBox() {
        BookImporter ftb = BookImporters.get(FtbQuestsImporter.ID);
        assertInstanceOf(FtbQuestsImporter.class, ftb);
        assertEquals("ftbquests", ftb.id());
        assertEquals("FTB Quests", ftb.displayName());
        assertEquals("ftbquests", ftb.defaultNamespace());
        assertTrue(ftb.supportsProgress());
        assertTrue(BookImporters.all().contains(ftb));
        assertNull(BookImporters.get("no_such_importer"));
    }

    @Test
    void registeringAddsByIdKeepingOrderAndRejectsATakenId() {
        Minimal first = new Minimal("test_minimal");
        BookImporters.register(first);
        assertSame(first, BookImporters.get("test_minimal"));
        IllegalStateException taken = assertThrows(IllegalStateException.class, () -> BookImporters.register(new Minimal("test_minimal")));
        assertEquals("The importer 'test_minimal' is already registered", taken.getMessage());
        assertSame(first, BookImporters.get("test_minimal"));
        assertEquals(1, BookImporters.all().stream().filter(importer -> importer.id().equals("test_minimal")).count());
        assertInstanceOf(FtbQuestsImporter.class, BookImporters.all().iterator().next(), "registration order is kept");
    }

    @Test
    void idsMustBeLowercaseWords() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () -> BookImporters.register(new Minimal("FTB-Quests")));
        assertEquals("Importer id must be lowercase letters, digits and _: FTB-Quests", error.getMessage());
        assertThrows(IllegalArgumentException.class, () -> BookImporters.register(new Minimal("")));
        assertNull(BookImporters.get("FTB-Quests"));
    }

    @Test
    void theListCannotBeChangedDirectly() {
        assertThrows(UnsupportedOperationException.class, () -> BookImporters.all().clear());
    }

    @Test
    void importersWithoutProgressSayWhy() throws Exception {
        BookImporter minimal = new Minimal("test_book_only");
        assertEquals("test_book_only", minimal.defaultNamespace(), "the namespace defaults to the id");
        assertFalse(minimal.supportsProgress());
        UnsupportedOperationException source = assertThrows(UnsupportedOperationException.class, () -> minimal.defaultProgressSource(null));
        assertEquals("test_book_only does not import progress", source.getMessage());
        UnsupportedOperationException convert = assertThrows(UnsupportedOperationException.class,
                () -> minimal.convertProgress(Path.of("x"), new ImportIdMap("test_book_only", "ns")));
        assertEquals("test_book_only does not import progress", convert.getMessage());
        assertEquals("ns", minimal.convert(Path.of("x"), new ImportOptions("ns")).ids().namespace);
    }
}
