package com.daqem.questlines.book;

/**
 * Who owns a quest's progress. Rewards are always claimed per player, so every member of a team gets them once.
 */
public enum ProgressScope {
    /** Each player has their own progress (default). */
    PLAYER,
    /** Progress is shared with the player's team from the active team provider; a player without a team plays alone. */
    TEAM,
    /** One progress for the whole server, for community goals. */
    SERVER;

    /** Reads {@code scope}; see {@link BookEnums#parse}. */
    public static ProgressScope parse(String value) {
        return BookEnums.parse(values(), "scope", value);
    }

    public boolean isShared() {
        return this != PLAYER;
    }
}
