package com.daqem.questlines.progress;

/**
 * State of a quest for one player.
 */
public enum QuestState {
    /** Requirements are not met yet. */
    LOCKED,
    /** Requirements are met, waiting for the player to accept the quest ({@code accept: manual}). */
    AVAILABLE,
    /** Unlocked; objectives are counting. */
    ACTIVE,
    /** All required objectives are done; rewards are waiting to be claimed. */
    COMPLETED,
    /** Completed and rewards claimed. */
    CLAIMED,
    /** Another quest in the same exclusive group was chosen. */
    EXCLUDED,
    /** A timed quest ran out of time. Repeating quests start over at their next reset. */
    FAILED;

    public boolean isDone() {
        return this == COMPLETED || this == CLAIMED;
    }
}
