package com.daqem.questlines.importer;

import org.jetbrains.annotations.Nullable;

/**
 * Settings of one book import.
 *
 * @param namespace the book namespace to write to, {@code config/questlines/book/<namespace>/}
 * @param validator checks pieces against the running game
 * @param previous  the id map of an earlier import into the same namespace, reused so ids stay stable
 */
public record ImportOptions(String namespace, ImportValidator validator, @Nullable ImportIdMap previous) {

    public ImportOptions(String namespace) {
        this(namespace, ImportValidator.ACCEPT_ALL, null);
    }
}
