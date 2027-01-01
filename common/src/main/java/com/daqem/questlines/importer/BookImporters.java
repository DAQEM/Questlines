package com.daqem.questlines.importer;

import com.daqem.questlines.importer.ftb.FtbQuestsImporter;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The registered {@link BookImporter}s, in registration order. Register during mod initialization, before commands
 * are built; registration is thread-safe.
 */
public final class BookImporters {

    private static final Map<String, BookImporter> IMPORTERS = new LinkedHashMap<>();

    static {
        register(new FtbQuestsImporter());
    }

    private BookImporters() {
    }

    /**
     * Registers an importer under its id.
     *
     * @throws IllegalArgumentException when the id is not lowercase letters, digits and {@code _}
     * @throws IllegalStateException    when an importer with that id is already registered
     */
    public static synchronized void register(BookImporter importer) {
        if (!importer.id().matches("[a-z0-9_]+")) {
            throw new IllegalArgumentException("Importer id must be lowercase letters, digits and _: " + importer.id());
        }
        if (IMPORTERS.putIfAbsent(importer.id(), importer) != null) {
            throw new IllegalStateException("The importer '" + importer.id() + "' is already registered");
        }
    }

    public static synchronized @Nullable BookImporter get(String id) {
        return IMPORTERS.get(id);
    }

    /** The importers in registration order; a copy that cannot be changed. */
    public static synchronized Collection<BookImporter> all() {
        return List.copyOf(IMPORTERS.values());
    }
}
