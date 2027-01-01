package com.daqem.questlines.team;

import com.daqem.questlines.progress.QuestProgress;
import com.daqem.questlines.team.TeamMerge.JoinPolicy;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TeamMergeTest {

    private static QuestProgress progress(int logs, int stone) {
        QuestProgress progress = new QuestProgress();
        progress.setCount("logs", logs);
        progress.setCount("stone", stone);
        return progress;
    }

    private static QuestProgress completed(int completions, long at) {
        QuestProgress progress = progress(10, 10);
        progress.setCompletions(completions);
        progress.setCompletedAt(at);
        return progress;
    }

    @Test
    void highestMergesCountsOfTheSameRound() {
        QuestProgress merged = TeamMerge.join(JoinPolicy.HIGHEST, progress(3, 8), progress(5, 2));
        assertEquals(5, merged.count("logs"));
        assertEquals(8, merged.count("stone"));
    }

    @Test
    void highestKeepsTheRecordThatIsAhead() {
        QuestProgress merged = TeamMerge.join(JoinPolicy.HIGHEST, progress(9, 9), completed(1, 100));
        assertTrue(merged.isCompleted(), "A completed record beats any partial progress");
        assertEquals(1, merged.completions());

        // More completions win, with their cooldown, even if the other record is further in its current round.
        QuestProgress veteran = completed(3, 500);
        veteran.restart();
        veteran.setCount("logs", 1);
        merged = TeamMerge.join(JoinPolicy.HIGHEST, completed(1, 100), veteran);
        assertEquals(3, merged.completions());
        assertFalse(merged.isCompleted());
        assertEquals(1, merged.count("logs"));
    }

    @Test
    void highestKeepsTheEarlierCompletionSoCooldownsEndSooner() {
        QuestProgress merged = TeamMerge.join(JoinPolicy.HIGHEST, completed(2, 500), completed(2, 200));
        assertEquals(200, merged.completedAt());
        assertEquals(2, merged.completions());
    }

    @Test
    void failedRecordsLoseToActiveOnes() {
        QuestProgress failed = progress(9, 9);
        failed.setFailedAt(50);
        QuestProgress merged = TeamMerge.join(JoinPolicy.HIGHEST, failed, progress(1, 0));
        assertFalse(merged.isFailed());
        assertEquals(1, merged.count("logs"));
    }

    @Test
    void keepTeamIgnoresThePlayer() {
        assertEquals(3, TeamMerge.join(JoinPolicy.TEAM, progress(3, 0), progress(9, 9)).count("logs"));
        assertNull(TeamMerge.join(JoinPolicy.TEAM, null, progress(9, 9)));
    }

    @Test
    void keepPlayerReplacesTheTeamWhereThePlayerHasProgress() {
        assertEquals(1, TeamMerge.join(JoinPolicy.PLAYER, progress(9, 9), progress(1, 0)).count("logs"));
        assertEquals(9, TeamMerge.join(JoinPolicy.PLAYER, progress(9, 9), null).count("logs"));
        assertNull(TeamMerge.join(JoinPolicy.PLAYER, null, new QuestProgress()));
    }

    @Test
    void mergedRecordsCarryNoClaimButPersonalClaimsAreKept() {
        QuestProgress personal = completed(1, 100);
        personal.setClaimed(true);
        QuestProgress merged = TeamMerge.join(JoinPolicy.HIGHEST, null, personal);
        assertFalse(merged.isClaimed(), "Claims stay with each member");
        QuestProgress claim = TeamMerge.claimRecord(personal);
        assertTrue(claim.isClaimed());
        assertEquals(1, claim.completions());
        assertNull(TeamMerge.claimRecord(progress(1, 1)));
    }

    @Test
    void leavingWithACopyKeepsCompletionsAndTheClaim() {
        QuestProgress team = completed(2, 300);
        team.addContribution(new UUID(0, 1), 4);
        team.grantedOnce().add(0);
        QuestProgress copy = TeamMerge.leaveCopy(team, true);
        assertEquals(2, copy.completions());
        assertEquals(300, copy.completedAt());
        assertTrue(copy.isClaimed());
        assertTrue(copy.contributions().isEmpty() && copy.grantedOnce().isEmpty());
        assertEquals(4, team.contribution(new UUID(0, 1)), "The team's record is not changed");
        assertNull(TeamMerge.leaveCopy(null, false));
    }

    @Test
    void parsesPolicies() {
        assertEquals(JoinPolicy.TEAM, JoinPolicy.parse("team"));
        assertEquals(JoinPolicy.PLAYER, JoinPolicy.parse("keep_player"));
        assertEquals(JoinPolicy.HIGHEST, JoinPolicy.parse("anything else"));
        assertEquals(TeamMerge.LeavePolicy.COPY, TeamMerge.LeavePolicy.parse("copy"));
        assertEquals(TeamMerge.LeavePolicy.PERSONAL, TeamMerge.LeavePolicy.parse("personal"));
    }
}
