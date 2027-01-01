package com.daqem.questlines.book;

import java.util.Locale;

/**
 * Whether objectives of a quest can be completed in any order or must be done one after another.
 */
public enum ObjectiveOrder {
    /** Objectives can progress in any order. */
    ANY,
    /** Each objective unlocks once every earlier required objective is complete. */
    SEQUENTIAL;

    /** Reads {@code objectives_order}; see {@link BookEnums#parse}. */
    public static ObjectiveOrder parse(String value) {
        return BookEnums.parse(values(), "objectives_order", value);
    }

    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
