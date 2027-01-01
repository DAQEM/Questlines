package com.daqem.questlines.engine;

import com.daqem.questlines.book.Quest;
import com.daqem.questlines.config.QuestlinesServerConfig;
import com.daqem.questlines.progress.QuestProgress;
import com.daqem.questlines.team.TeamMerge;
import org.junit.jupiter.api.Test;

import static com.daqem.questlines.support.TestQuests.quest;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link TeamTransitions}' policies and the summary its previews show. Moving progress between holders reads world
 * data and needs a running server.
 */
class TeamTransitionsTest {

    private final Quest quest = quest("q").objective("logs", 8, false).objective("stone", 2, false)
            .objective("bonus", 5, true).build();

    private String describe(QuestProgress progress, boolean claimed) {
        return TeamTransitions.describe(quest, progress, claimed).getString();
    }

    @Test
    void policiesComeFromTheServerConfig() {
        String join = QuestlinesServerConfig.JOIN_POLICY.get();
        String leave = QuestlinesServerConfig.LEAVE_POLICY.get();
        try {
            assertEquals(TeamMerge.JoinPolicy.HIGHEST, TeamTransitions.joinPolicy(), "The default join policy");
            assertEquals(TeamMerge.LeavePolicy.PERSONAL, TeamTransitions.leavePolicy(), "The default leave policy");
            QuestlinesServerConfig.JOIN_POLICY.set("team");
            QuestlinesServerConfig.LEAVE_POLICY.set("copy");
            assertEquals(TeamMerge.JoinPolicy.TEAM, TeamTransitions.joinPolicy());
            assertEquals(TeamMerge.LeavePolicy.COPY, TeamTransitions.leavePolicy());
        } finally {
            QuestlinesServerConfig.JOIN_POLICY.set(join);
            QuestlinesServerConfig.LEAVE_POLICY.set(leave);
        }
    }

    @Test
    void describesMissingAndEmptyRecordsAsNotStarted() {
        assertEquals("Not started", TeamTransitions.describe(quest, null, false).getString());
        assertEquals("Not started", describe(new QuestProgress(), false));
    }

    @Test
    void describesProgressAsAPercentageOfRequiredObjectives() {
        QuestProgress progress = new QuestProgress();
        progress.setCount("logs", 4);
        progress.setCount("bonus", 5);
        assertEquals("40%", describe(progress, false), "4 of 10 required; optional objectives do not count");
        progress.setCount("logs", 99);
        assertEquals("80%", describe(progress, false), "Counts above the target are capped");
    }

    @Test
    void describesCompletedClaimedAndFailedRecords() {
        QuestProgress completed = new QuestProgress();
        completed.setCompletedAt(1L);
        completed.setCompletions(1);
        assertEquals("Completed", describe(completed, false));
        assertEquals("Claimed", describe(completed, true));

        QuestProgress failed = new QuestProgress();
        failed.setFailedAt(5L);
        assertEquals("Failed", describe(failed, false));
    }

    @Test
    void mentionsEarlierCompletionsOfARepeatingQuest() {
        QuestProgress again = new QuestProgress();
        again.setCompletions(3);
        again.setCount("logs", 8);
        assertEquals("80%, done 3x", describe(again, false));

        QuestProgress repeatDone = new QuestProgress();
        repeatDone.setCompletedAt(1L);
        repeatDone.setCompletions(2);
        assertEquals("Claimed, done 2x", describe(repeatDone, true));
    }
}
