package com.daqem.questlines.importer;

import net.minecraft.server.MinecraftServer;

import java.io.IOException;
import java.nio.file.Path;

/**
 * Converts a quest book from another format into Questlines book documents. Importers are registered with
 * {@link BookImporters#register} during mod initialization and become {@code /questlines import <id> [path]} and, when
 * they support progress, {@code /questlines import <id> progress [path]}.
 *
 * <p>Implementations only read and convert. Questlines validates the result, writes it through the editor's publish
 * path (with a backup) and saves the id map and report.
 */
public interface BookImporter {

    /** Lowercase name used in commands and file names, for example {@code ftbquests}. */
    String id();

    /** Human readable name, for reports. */
    String displayName();

    /** The namespace imported books go to unless the command names one. */
    default String defaultNamespace() {
        return id();
    }

    /** Where the book is read from when the command gives no path. */
    Path defaultSource(MinecraftServer server);

    /**
     * Reads and converts a book.
     *
     * @throws IOException when the source cannot be read at all; problems with single objects go to the report
     */
    ImportResult convert(Path source, ImportOptions options) throws IOException;

    /** Whether {@link #convertProgress} is implemented. */
    default boolean supportsProgress() {
        return false;
    }

    /** Where player progress is read from when the command gives no path. */
    default Path defaultProgressSource(MinecraftServer server) {
        throw new UnsupportedOperationException(id() + " does not import progress");
    }

    /**
     * Reads player progress of a book imported earlier and translates it with that import's id map.
     *
     * @throws IOException when the source cannot be read at all
     */
    default ProgressImport convertProgress(Path source, ImportIdMap ids) throws IOException {
        throw new UnsupportedOperationException(id() + " does not import progress");
    }
}
