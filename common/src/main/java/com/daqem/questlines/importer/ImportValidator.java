package com.daqem.questlines.importer;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.jetbrains.annotations.Nullable;

/**
 * Checks converted pieces against the running game before they go into the book, so one item from a mod that is not
 * installed costs one objective (reported, replaced by a placeholder) instead of failing the whole quest. Every method
 * returns {@code null} when the piece loads, or the reason it does not.
 */
public interface ImportValidator {

    /** Accepts everything; for tests and offline conversion. */
    ImportValidator ACCEPT_ALL = new ImportValidator() {
    };

    /** An objective as it would appear in a quest file. */
    default @Nullable String objective(JsonObject objective) {
        return null;
    }

    /** A reward that does not reference a reward table. */
    default @Nullable String reward(JsonObject reward) {
        return null;
    }

    /** An item stack ({@code "minecraft:stone"} or {@code {id, count, components}}), as used by icons and rewards. */
    default @Nullable String item(JsonElement item) {
        return null;
    }

    /** A JSON text component. */
    default @Nullable String text(JsonElement component) {
        return null;
    }
}
