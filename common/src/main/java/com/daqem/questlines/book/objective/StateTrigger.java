package com.daqem.questlines.book.objective;

/**
 * What makes a {@link ObjectiveKind#STATE} objective worth re-evaluating. The engine re-checks objectives on the tick
 * after a matching server-side change, and checks {@link #POLL} objectives on the configured interval.
 */
public enum StateTrigger {
    /** The player's inventory or equipment changed. */
    INVENTORY,
    /** A statistic changed. */
    STAT,
    /** The player entered another biome, dimension or structure. */
    LOCATION,
    /** Experience level or points changed. */
    EXPERIENCE,
    /** A player or server stage was added or removed. */
    STAGE,
    /** No event covers it; re-check on the state check interval. The default for third-party objectives. */
    POLL
}
