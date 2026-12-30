package com.daqem.questlines.book;

import java.util.Locale;

/**
 * Whether an unlocked quest starts tracking automatically or waits for the player to accept it.
 */
public enum AcceptMode {
    /** Becomes active as soon as its requirements are met. */
    AUTO,
    /** Enters {@code AVAILABLE} when unlocked and becomes active once the player accepts it. */
    MANUAL;

    /** Reads {@code accept}; see {@link BookEnums#parse}. */
    public static AcceptMode parse(String value) {
        return BookEnums.parse(values(), "accept", value);
    }

    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }
}
