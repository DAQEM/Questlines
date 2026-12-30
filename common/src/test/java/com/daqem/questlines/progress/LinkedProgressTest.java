package com.daqem.questlines.progress;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link LinkedProgress}: one member's view of a shared record, with the reward claim kept per member and round. */
class LinkedProgressTest {

    private final QuestProgress shared = new QuestProgress();
    private final QuestProgress own = new QuestProgress();
    private final LinkedProgress linked = new LinkedProgress(shared, own);

    @Test
    void objectivesTimersAndCompletionLiveInTheSharedRecord() {
        linked.setCount("logs", 4);
        linked.setStartedAt(10L);
        linked.setAccepted(true);
        linked.setCompletedAt(20L);
        linked.setCompletions(2);
        linked.setFailedAt(30L);
        linked.addContribution(UUID.randomUUID(), 3);
        linked.grantedOnce().add(1);

        assertEquals(4, shared.count("logs"));
        assertEquals(Map.of("logs", 4), linked.counts());
        assertEquals(10L, shared.startedAt());
        assertTrue(shared.isAccepted());
        assertEquals(20L, shared.completedAt());
        assertEquals(2, shared.completions());
        assertEquals(30L, shared.failedAt());
        assertTrue(linked.isFailed());
        assertTrue(linked.isStarted());
        assertTrue(linked.isCompleted());
        assertSame(shared.contributions(), linked.contributions());
        assertSame(shared.grantedOnce(), linked.grantedOnce());
        assertTrue(own.counts().isEmpty(), "Nothing but the claim is written to the member's own record");
    }

    @Test
    void readsWhatAnotherMemberChanged() {
        shared.setCount("stone", 7);
        shared.setCompletedAt(5L);
        assertEquals(7, linked.count("stone"));
        assertEquals(5L, linked.completedAt());
    }

    @Test
    void aClaimCountsForTheRoundItWasMadeIn() {
        shared.setCompletedAt(1L);
        shared.setCompletions(1);
        linked.setClaimed(true);
        assertTrue(linked.isClaimed());
        assertTrue(own.isClaimed());
        assertEquals(1, own.completions(), "The claim remembers its round");
        assertFalse(shared.isClaimed(), "Other members still claim on their own");

        shared.setCompletions(2);
        assertFalse(linked.isClaimed(), "A claim from an earlier round does not count");

        linked.setClaimed(false);
        assertFalse(own.isClaimed());
        assertEquals(0, own.completions());
    }

    @Test
    void restartClearsTheRoundAndTheMembersClaim() {
        shared.setCount("logs", 4);
        shared.setCompletedAt(1L);
        shared.setCompletions(1);
        linked.setClaimed(true);

        linked.restart();
        assertEquals(0, shared.count("logs"));
        assertFalse(shared.isCompleted());
        assertEquals(1, shared.completions(), "The completion count survives a restart");
        assertFalse(own.isClaimed());
        assertEquals(0, own.completions());
        assertFalse(linked.isClaimed());
    }

    @Test
    void isEmptyOnlyWhenBothRecordsAre() {
        assertTrue(linked.isEmpty());
        own.setClaimed(true);
        assertFalse(linked.isEmpty());
        own.setClaimed(false);
        shared.setCount("logs", 1);
        assertFalse(linked.isEmpty());
    }

    @Test
    void mergesIntoTheSharedRecord() {
        QuestProgress older = new QuestProgress();
        older.setCount("logs", 9);
        linked.mergeFrom(older);
        assertEquals(9, shared.count("logs"));
        assertTrue(own.counts().isEmpty());
    }
}
