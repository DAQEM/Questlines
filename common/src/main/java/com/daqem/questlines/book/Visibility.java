package com.daqem.questlines.book;

/**
 * When a quest is shown to a player. Quests that are not visible are never sent to the client.
 */
public enum Visibility {
    /** Always shown, even while locked. */
    ALWAYS,
    /** Shown once at least one required quest is visible (or the quest has no requirements). */
    REQUIREMENTS_VISIBLE,
    /** Shown only once the quest is unlocked. */
    UNLOCKED,
    /** Shown only once the quest is completed. */
    COMPLETED,
    /** Never shown in the quest book; still tracks and completes in the background. */
    NEVER;

    /** Reads {@code visibility}; see {@link BookEnums#parse}. */
    public static Visibility parse(String value) {
        return BookEnums.parse(values(), "visibility", value);
    }
}
