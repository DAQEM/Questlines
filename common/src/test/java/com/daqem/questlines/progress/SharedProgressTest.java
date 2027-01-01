package com.daqem.questlines.progress;

import com.mojang.serialization.JsonOps;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SharedProgressTest {

    private static final Identifier SHARED = Identifier.fromNamespaceAndPath("pack", "line/team_goal");
    private static final Identifier OWN = Identifier.fromNamespaceAndPath("pack", "line/solo");

    private static PlayerQuestData member(PlayerQuestData holder) {
        return new PlayerQuestData().routed(quest -> quest.equals(SHARED) ? holder : null);
    }

    @Test
    void membersShareObjectivesButClaimOnTheirOwn() {
        PlayerQuestData team = new PlayerQuestData();
        PlayerQuestData alice = member(team);
        PlayerQuestData bob = member(team);

        alice.getOrCreate(SHARED).setCount("logs", 2);
        alice.getOrCreate(OWN).setCount("logs", 5);
        assertEquals(2, bob.get(SHARED).count("logs"), "Objective progress is shared");
        assertEquals(0, bob.get(OWN).count("logs"), "Player scoped quests stay personal");

        QuestProgress progress = bob.getOrCreate(SHARED);
        progress.setCompletedAt(10);
        progress.setCompletions(1);
        assertTrue(alice.get(SHARED).isCompleted());

        alice.getOrCreate(SHARED).setClaimed(true);
        assertTrue(alice.get(SHARED).isClaimed());
        assertFalse(bob.get(SHARED).isClaimed(), "Each member claims the rewards once");
        bob.getOrCreate(SHARED).setClaimed(true);

        // A new round of a repeating quest needs a new claim from everyone.
        alice.getOrCreate(SHARED).restart();
        assertEquals(0, bob.get(SHARED).count("logs"));
        assertEquals(1, bob.get(SHARED).completions());
        bob.getOrCreate(SHARED).setCompletedAt(20);
        bob.getOrCreate(SHARED).setCompletions(2);
        assertFalse(alice.get(SHARED).isClaimed());
        assertFalse(bob.get(SHARED).isClaimed(), "A claim from an earlier round does not count");

        // The player's own record keeps only the claim, so it saves without the shared counts.
        var json = PlayerQuestData.CODEC.encodeStart(JsonOps.INSTANCE, alice).getOrThrow().toString();
        assertFalse(json.contains("\"logs\":2"), json);

        alice.resetAll(List.of(SHARED));
        assertFalse(bob.get(SHARED).isStarted(), "Resetting a member resets the shared progress");
        assertTrue(team.get(SHARED).isEmpty());
    }

    @Test
    void withoutAHolderProgressIsPersonal() {
        PlayerQuestData data = new PlayerQuestData().routed(quest -> null);
        data.getOrCreate(SHARED).setCount("logs", 1);
        assertEquals(1, data.get(SHARED).count("logs"));
        assertEquals("team/party:abc", SharedProgress.teamKey("party:abc"));
    }

    @Test
    void aRoutedViewWritesTheRecordWithoutRoutingIt() {
        PlayerQuestData holder = new PlayerQuestData();
        PlayerQuestData stored = new PlayerQuestData();
        PlayerQuestData view = stored.routed(quest -> quest.equals(SHARED) ? holder : null);
        view.getOrCreate(SHARED).setCount("logs", 3);
        view.setRewardsFrozen(true);
        view.pinned().add(SHARED);

        assertEquals(3, holder.get(SHARED).count("logs"));
        assertEquals(0, stored.get(SHARED).count("logs"), "The stored record itself stays unrouted");
        assertTrue(stored.rewardsFrozen(), "The view writes the stored record");
        assertTrue(stored.pinned().contains(SHARED));
    }
}
