package com.daqem.questlines.book.objective;

import com.daqem.questlines.book.BookEnums;

/**
 * What an event objective counts.
 */
public enum CountMode {
    /** Each time the action fires adds one. */
    OCCURRENCES,
    /** Each time the action fires adds the size of the item stack involved (crafting, smelting, fishing). */
    ITEM_COUNT,
    /** Counts whole blocks (100 cm) travelled from cumulative movement distance. */
    DISTANCE;

    /** Reads {@code count_mode}; see {@link BookEnums#parse}. */
    public static CountMode parse(String value) {
        return BookEnums.parse(values(), "count_mode", value);
    }
}
