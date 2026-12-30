package com.daqem.questlines.book;

public enum QuestShape {
    CIRCLE,
    SQUARE,
    DIAMOND,
    HEXAGON;

    /** Reads {@code shape}; see {@link BookEnums#parse}. */
    public static QuestShape parse(String value) {
        return BookEnums.parse(values(), "shape", value);
    }
}
