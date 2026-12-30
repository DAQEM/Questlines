package com.daqem.questlines.book;

import com.daqem.arc.data.condition.AndCondition;
import com.daqem.arc.data.condition.OrCondition;
import com.daqem.questlines.book.reward.QuestUnlockReward;
import com.daqem.questlines.integration.arc.HasStageCondition;
import com.daqem.questlines.integration.arc.QuestActiveCondition;
import com.daqem.questlines.integration.arc.QuestCompletedCondition;
import com.daqem.questlines.integration.arc.QuestlineProgressCondition;
import com.daqem.questlines.support.TestQuests;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static com.daqem.questlines.support.TestQuests.id;
import static com.daqem.questlines.support.TestQuests.quest;
import static org.junit.jupiter.api.Assertions.*;

/** The unreachable-quest lint with Arc conditions and availability windows. */
class BookLintConditionsTest {

    private static final ZoneId UTC = ZoneOffset.UTC;
    /** Wednesday 2027-01-06 12:00 UTC. */
    private static final long NOW = at(2027, 1, 6, 12);

    private static long at(int year, int month, int day, int hour) {
        return LocalDateTime.of(year, month, day, hour, 0).toInstant(ZoneOffset.UTC).toEpochMilli();
    }

    private static List<BookProblem> lint(Quest... quests) {
        List<BookProblem> problems = new ArrayList<>();
        BookLint.unreachable(TestQuests.book(quests), problems, NOW, UTC);
        return problems;
    }

    private static List<String> about(List<BookProblem> problems, String path) {
        return problems.stream().filter(p -> p.source().equals(id(path))).map(BookProblem::message).toList();
    }

    private static QuestCompletedCondition completed(String path) {
        return new QuestCompletedCondition(false, id(path));
    }

    @Test
    void questsGatedByImpossibleQuestConditionsAndTheirDependentsAreReported() {
        List<BookProblem> problems = lint(
                quest("start").build(),
                quest("ghost").conditions(completed("missing")).build(),
                quest("after_ghost").requires("ghost").build(),
                quest("not_ghost").conditions(new QuestCompletedCondition(true, id("missing"))).build(),
                quest("either").conditions(new OrCondition(false, List.of(completed("missing"), completed("start")))).build(),
                quest("both").conditions(new AndCondition(false, List.of(completed("start"), new QuestActiveCondition(false, id("ghost"))))).build(),
                quest("not_both").conditions(new AndCondition(true, List.of(completed("missing")))).build(),
                quest("stage").conditions(new HasStageCondition(false, "never_granted")).build(),
                quest("after_start").conditions(completed("start")).build());

        assertTrue(about(problems, "ghost").getFirst().contains("condition 1 (quest_completed test:missing) can never be true"), problems::toString);
        assertTrue(about(problems, "after_ghost").getFirst().contains("test:ghost"), problems::toString);
        assertEquals(1, about(problems, "both").size(), problems::toString);
        for (String fine : List.of("start", "not_ghost", "either", "not_both", "stage", "after_start")) {
            assertTrue(about(problems, fine).isEmpty(), fine + ": " + problems);
        }
        assertEquals("conditions", problems.stream().filter(p -> p.source().equals(id("ghost"))).findFirst().orElseThrow().field());
    }

    @Test
    void conditionCyclesNeverUnlock() {
        List<BookProblem> problems = lint(
                quest("a").conditions(completed("b")).build(),
                quest("b").conditions(new QuestActiveCondition(false, id("a"))).build());
        assertEquals(2, problems.size(), problems::toString);
    }

    @Test
    void questlineProgressNeedsEnoughReachableQuests() {
        List<BookProblem> problems = lint(
                quest("other/one").questline("other").build(),
                quest("other/dead").questline("other").conditions(completed("missing")).build(),
                quest("two").conditions(new QuestlineProgressCondition(false, id("other"), 2, 0)).build(),
                quest("one").conditions(new QuestlineProgressCondition(false, id("other"), 1, 0)).build(),
                quest("half").conditions(new QuestlineProgressCondition(false, id("other"), 0, 50)).build(),
                quest("most").conditions(new QuestlineProgressCondition(false, id("other"), 0, 75)).build(),
                quest("all").conditions(new QuestlineProgressCondition(false, id("other"), 0, 0)).build(),
                quest("nowhere").conditions(new QuestlineProgressCondition(false, id("no_such_line"), 1, 0)).build());

        for (String dead : List.of("other/dead", "two", "most", "all", "nowhere")) {
            assertEquals(1, about(problems, dead).size(), dead + ": " + problems);
        }
        for (String fine : List.of("other/one", "one", "half")) {
            assertTrue(about(problems, fine).isEmpty(), fine + ": " + problems);
        }
    }

    @Test
    void windowsThatNeverOpenAgainAreReported() {
        QuestTiming ended = new QuestTiming(QuestTiming.Repeat.NONE, 0, null, 0, 0, 0, at(2026, 12, 26, 0), null, 0, Set.of(), List.of());
        QuestTiming later = new QuestTiming(QuestTiming.Repeat.NONE, 0, null, 0, 0, at(2027, 12, 24, 0), 0, null, 0, Set.of(), List.of());
        // Fridays 18:00 for 4 hours, but only from Thursday 2027-01-07 to the start of Friday: never open.
        CronSchedule fridays = CronSchedule.parse("0 18 * * FRI");
        QuestTiming missed = new QuestTiming(QuestTiming.Repeat.NONE, 0, null, 0, 0, at(2027, 1, 7, 0), at(2027, 1, 8, 0),
                fridays, 4 * 3_600_000L, Set.of(), List.of());
        QuestTiming weekly = new QuestTiming(QuestTiming.Repeat.NONE, 0, null, 0, 0, 0, 0, fridays, 4 * 3_600_000L, Set.of(), List.of());
        QuestTiming fits = new QuestTiming(QuestTiming.Repeat.NONE, 0, null, 0, 0, at(2027, 1, 8, 19), at(2027, 1, 9, 0),
                fridays, 4 * 3_600_000L, Set.of(), List.of());

        List<BookProblem> problems = lint(
                quest("ended").timing(ended).build(),
                quest("after_ended").requires("ended").build(),
                quest("later").timing(later).build(),
                quest("missed").timing(missed).build(),
                quest("weekly").timing(weekly).build(),
                quest("fits").timing(fits).build());

        assertTrue(about(problems, "ended").getFirst().contains("availability window ended at 2026-12-26T00:00"), problems::toString);
        assertEquals(1, about(problems, "after_ended").size(), problems::toString);
        assertTrue(about(problems, "missed").getFirst().contains("never opens"), problems::toString);
        for (String fine : List.of("later", "weekly", "fits")) {
            assertTrue(about(problems, fine).isEmpty(), fine + ": " + problems);
        }
    }

    @Test
    void unlockRewardsReachQuestsWhateverTheyNeed() {
        List<BookProblem> problems = lint(
                quest("key").rewards(new QuestUnlockReward(null, null, id("door"), false)).build(),
                quest("door").conditions(completed("missing")).build(),
                quest("behind_door").requires("door").build());
        assertTrue(problems.isEmpty(), problems::toString);
    }

    @Test
    void unknownConditionsAreAssumedToPass() {
        assertEquals(BookLint.Truth.UNKNOWN, BookLint.conditionTruth(TestQuests.book(quest("a").build()),
                new HasStageCondition(true, "x"), Set.<Identifier>of()));
        assertEquals(BookLint.Truth.ALWAYS, BookLint.conditionTruth(TestQuests.book(quest("a").build()),
                new OrCondition(false, List.of(new QuestCompletedCondition(true, id("missing")))), Set.of()));
        assertEquals(BookLint.Truth.NEVER, BookLint.conditionTruth(TestQuests.book(quest("a").build()),
                new OrCondition(false, List.of()), Set.of()));
    }
}
