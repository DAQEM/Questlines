package com.daqem.questlines.book.objective;

/**
 * How progress for an objective is detected.
 */
public enum ObjectiveKind {
    /** Counted from game events through Arc actions. */
    EVENT,
    /** Re-checked against the player's state when relevant (for example inventory contents). */
    STATE,
    /** Items handed in from the quest book and consumed. */
    HAND_IN,
    /** Ticked off by the player in the quest book. */
    CHECKMARK;

    /** Advanced by a button in the quest book rather than by the game. */
    public boolean isManual() {
        return this == HAND_IN || this == CHECKMARK;
    }
}
