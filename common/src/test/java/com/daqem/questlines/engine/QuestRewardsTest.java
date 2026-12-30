package com.daqem.questlines.engine;

import com.daqem.knot.events.EventResult;
import com.daqem.questlines.api.QuestlinesEvents;
import com.daqem.questlines.book.ClaimMode;
import com.daqem.questlines.book.ProgressScope;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.reward.ChoiceReward;
import com.daqem.questlines.book.reward.Reward;
import com.daqem.questlines.book.reward.RewardScope;
import com.daqem.questlines.progress.PlayerQuestData;
import com.daqem.questlines.progress.QuestProgress;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStackTemplate;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.daqem.questlines.support.TestQuests.book;
import static com.daqem.questlines.support.TestQuests.id;
import static com.daqem.questlines.support.TestQuests.quest;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link QuestRewards}' claim rules, on updates without a player: the rewards here only count their grants. */
class QuestRewardsTest {

    /** A reward that counts how often it was granted. */
    private static final class Counting extends Reward {
        int granted;

        Counting() {
            super(null, null);
        }

        @Override
        public Identifier type() {
            return id("counting");
        }

        @Override
        public void grant(ServerPlayer player) {
            granted++;
        }

        @Override
        protected Component describe() {
            return Component.literal("counting");
        }

        @Override
        protected @Nullable ItemStackTemplate defaultIcon() {
            return null;
        }
    }

    private static QuestUpdate update(QuestBook book, PlayerQuestData data) {
        return new QuestUpdate(null, book, data);
    }

    @Test
    void autoClaimIsDueForCompletedAutomaticQuestsWithoutChoices() {
        Quest auto = quest("auto").claim(ClaimMode.AUTO).reward().build();
        Quest manual = quest("manual").reward().build();
        Quest choice = quest("choice").claim(ClaimMode.AUTO)
                .rewards(new ChoiceReward(null, null, List.of(new Counting(), new Counting()))).build();
        QuestBook book = book(auto, manual, choice);
        PlayerQuestData data = new PlayerQuestData();

        assertFalse(QuestRewards.autoClaimDue(book, data, auto), "Not completed yet");
        for (Quest quest : List.of(auto, manual, choice)) {
            data.getOrCreate(quest.id()).setCompletedAt(1L);
        }
        assertTrue(QuestRewards.autoClaimDue(book, data, auto));
        assertFalse(QuestRewards.autoClaimDue(book, data, manual));
        assertFalse(QuestRewards.autoClaimDue(book, data, choice), "A reward choice always waits for the player");
        data.getOrCreate(auto.id()).setClaimed(true);
        assertFalse(QuestRewards.autoClaimDue(book, data, auto), "Already claimed");
    }

    @Test
    void everyChoiceRewardNeedsAValidPick() {
        Quest quest = quest("q").rewards(new Counting(), new ChoiceReward(null, null, List.of(new Counting(), new Counting()))).build();
        assertFalse(QuestRewards.choicesValid(quest, Map.of()));
        assertTrue(QuestRewards.choicesValid(quest, Map.of(1, 0)));
        assertTrue(QuestRewards.choicesValid(quest, Map.of(0, 7, 1, 1)), "Picks for plain rewards are ignored");
        assertFalse(QuestRewards.choicesValid(quest, Map.of(1, 2)));
        assertFalse(QuestRewards.choicesValid(quest, Map.of(1, -1)));
        assertFalse(QuestRewards.choicesValid(quest, Map.of(0, 1)), "The pick belongs to the choice's own index");
        assertTrue(QuestRewards.choicesValid(quest("plain").reward().build(), Map.of()));
    }

    @Test
    void grantMarksTheQuestClaimedAndHandsOutEachRewardOnce() {
        Counting first = new Counting();
        Counting second = new Counting();
        Counting picked = new Counting();
        Counting other = new Counting();
        Quest quest = quest("q").rewards(first, second, new ChoiceReward(null, null, List.of(other, picked))).build();
        QuestBook book = book(quest);
        PlayerQuestData data = new PlayerQuestData();
        data.getOrCreate(quest.id()).setCompletedAt(1L);

        QuestUpdate update = update(book, data);
        assertTrue(QuestRewards.grant(update, quest, data.getOrCreate(quest.id()), Map.of(2, 1)));
        assertTrue(data.get(quest.id()).isClaimed());
        assertTrue(update.changed.contains(quest.id()));
        assertEquals(1, first.granted);
        assertEquals(1, second.granted);
        assertEquals(1, picked.granted, "The picked option of the choice");
        assertEquals(0, other.granted);

        assertFalse(QuestRewards.grant(update(book, data), quest, data.getOrCreate(quest.id()), Map.of(2, 1)));
        assertEquals(1, first.granted, "A claimed quest gives nothing again");
    }

    @Test
    void frozenRewardsAndCancelledClaimsGiveNothing() {
        Counting reward = new Counting();
        Quest quest = quest("q").rewards(reward).build();
        QuestBook book = book(quest);
        PlayerQuestData data = new PlayerQuestData();
        QuestProgress progress = data.getOrCreate(quest.id());
        progress.setCompletedAt(1L);

        data.setRewardsFrozen(true);
        assertFalse(QuestRewards.grant(update(book, data), quest, progress, Map.of()));
        data.setRewardsFrozen(false);

        QuestlinesEvents.QuestClaiming blocker = (player, q) -> EventResult.INTERRUPT_FALSE;
        QuestlinesEvents.QUEST_CLAIMING.register(blocker);
        try {
            assertFalse(QuestRewards.grant(update(book, data), quest, progress, Map.of()));
        } finally {
            QuestlinesEvents.QUEST_CLAIMING.unregister(blocker);
        }
        assertFalse(progress.isClaimed());
        assertEquals(0, reward.granted);
    }

    @Test
    void sharedQuestsGiveOnceRewardsToTheFirstMemberOnly() {
        Counting perMember = new Counting();
        Counting once = new Counting();
        once.withScope(new RewardScope(RewardScope.Kind.ONCE, 0));
        Quest quest = quest("team_goal").scope(ProgressScope.TEAM).rewards(perMember, once).build();
        QuestBook book = book(quest);
        PlayerQuestData team = new PlayerQuestData();
        PlayerQuestData alice = new PlayerQuestData().routed(id -> id.equals(quest.id()) ? team : null);
        PlayerQuestData bob = new PlayerQuestData().routed(id -> id.equals(quest.id()) ? team : null);
        alice.getOrCreate(quest.id()).setCompletedAt(1L);
        alice.getOrCreate(quest.id()).setCompletions(1);

        assertTrue(QuestRewards.grant(update(book, alice), quest, alice.getOrCreate(quest.id()), Map.of()));
        assertTrue(QuestRewards.grant(update(book, bob), quest, bob.getOrCreate(quest.id()), Map.of()));
        assertEquals(2, perMember.granted);
        assertEquals(1, once.granted);
        assertTrue(team.get(quest.id()).grantedOnce().contains(1));
    }

    @Test
    void theClaimedEventFiresAfterTheRewardsWereGranted() {
        Counting reward = new Counting();
        Quest quest = quest("q").rewards(reward).build();
        PlayerQuestData data = new PlayerQuestData();
        QuestProgress progress = data.getOrCreate(quest.id());
        progress.setCompletedAt(1L);
        List<Integer> grantedWhenFired = new ArrayList<>();
        QuestlinesEvents.QuestClaimed listener = (player, q) -> grantedWhenFired.add(reward.granted);
        QuestlinesEvents.QUEST_CLAIMED.register(listener);
        try {
            assertTrue(QuestRewards.grant(update(book(quest), data), quest, progress, Map.of()));
            assertEquals(List.of(1), grantedWhenFired);
        } finally {
            QuestlinesEvents.QUEST_CLAIMED.unregister(listener);
        }
    }
}
