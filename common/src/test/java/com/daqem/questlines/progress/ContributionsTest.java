package com.daqem.questlines.progress;

import com.daqem.questlines.book.reward.RewardScope;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ContributionsTest {

    private static final UUID ALICE = new UUID(0, 1);
    private static final UUID BOB = new UUID(0, 2);
    private static final UUID CAROL = new UUID(0, 3);

    @Test
    void leaderboardRanksByAmount() {
        QuestProgress progress = new QuestProgress();
        progress.addContribution(BOB, 2);
        progress.addContribution(ALICE, 3);
        progress.addContribution(BOB, 2);
        progress.addContribution(CAROL, 0);
        assertEquals(List.of(new QuestProgress.Contribution(BOB, 4), new QuestProgress.Contribution(ALICE, 3)), progress.leaderboard());
        assertEquals(1, progress.rank(BOB));
        assertEquals(2, progress.rank(ALICE));
        assertEquals(0, progress.rank(CAROL), "Players who added nothing have no place");
    }

    @Test
    void contributionsAreSavedAndClearedEachRound() {
        QuestProgress progress = new QuestProgress();
        progress.addContribution(ALICE, 5);
        progress.grantedOnce().add(1);
        var json = QuestProgress.CODEC.encodeStart(JsonOps.INSTANCE, progress).getOrThrow();
        QuestProgress decoded = QuestProgress.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        assertEquals(5, decoded.contribution(ALICE));
        assertTrue(decoded.grantedOnce().contains(1));
        decoded.restart();
        assertTrue(decoded.contributions().isEmpty() && decoded.grantedOnce().isEmpty());
    }

    @Test
    void membersShareContributions() {
        PlayerQuestData team = new PlayerQuestData();
        var quest = Identifier.fromNamespaceAndPath("pack", "goal");
        PlayerQuestData alice = new PlayerQuestData().routed(id -> team);
        PlayerQuestData bob = new PlayerQuestData().routed(id -> team);
        alice.getOrCreate(quest).addContribution(ALICE, 2);
        bob.getOrCreate(quest).addContribution(BOB, 1);
        assertEquals(2, bob.get(quest).leaderboard().size());
        assertEquals(1, bob.get(quest).rank(ALICE));
    }

    @Test
    void parsesRewardScopes() {
        assertEquals(RewardScope.MEMBER, RewardScope.parse(JsonParser.parseString("{}").getAsJsonObject()));
        assertEquals(new RewardScope(RewardScope.Kind.TOP, 3),
                RewardScope.parse(JsonParser.parseString("{\"reward_scope\": \"top\", \"top\": 3}").getAsJsonObject()));
        assertEquals(RewardScope.Kind.CONTRIBUTORS,
                RewardScope.parse(JsonParser.parseString("{\"reward_scope\": \"contributors\"}").getAsJsonObject()).kind());
        assertThrows(JsonParseException.class,
                () -> RewardScope.parse(JsonParser.parseString("{\"reward_scope\": \"everyone_else\"}").getAsJsonObject()));
    }
}
