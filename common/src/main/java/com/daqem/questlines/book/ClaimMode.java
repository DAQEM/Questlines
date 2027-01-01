package com.daqem.questlines.book;

/**
 * How the rewards of a quest are handed out on completion.
 */
public enum ClaimMode {
    /** The player claims rewards in the quest book. */
    MANUAL,
    /** Rewards are granted immediately and a toast is shown. */
    AUTO,
    /** Rewards are granted immediately without notification. */
    AUTO_SILENT;

    /** Reads {@code claim}; see {@link BookEnums#parse}. */
    public static ClaimMode parse(String value) {
        return BookEnums.parse(values(), "claim", value);
    }

    public boolean isAutomatic() {
        return this != MANUAL;
    }
}
