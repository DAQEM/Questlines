package com.daqem.questlines.engine;

import com.daqem.questlines.progress.PlayerQuestData;
import com.daqem.questlines.progress.QuestProgress;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

class PlaytestSandboxTest {

    private static final Identifier QUEST = Identifier.parse("pack:line/quest");
    private static final Identifier TEAM_QUEST = Identifier.parse("pack:line/team_quest");

    private static PlayerQuestData real() {
        PlayerQuestData data = new PlayerQuestData();
        QuestProgress progress = data.getOrCreate(QUEST);
        progress.setCount("logs", 3);
        data.pinned().add(QUEST);
        data.stages().add("pack:iron_age");
        data.inbox().add(new ItemStackTemplate(Items.DIAMOND));
        data.setReceivedBook(true);
        data.setTeam("party/abc");
        return data;
    }

    private static String snapshot(PlayerQuestData data) {
        return PlayerQuestData.CODEC.encodeStart(JsonOps.INSTANCE, data)
                .getOrThrow().toString();
    }

    @Test
    void sandboxChangesNeverReachRealProgress() {
        PlayerQuestData real = real();
        String before = snapshot(real);
        Playtest.Sandbox sandbox = Playtest.Sandbox.of(real, false);
        PlayerQuestData copy = sandbox.data();
        assertEquals(3, copy.get(QUEST).count("logs"), "The sandbox starts from a copy of real progress");
        assertTrue(copy.inbox().isEmpty(), "The reward inbox is never copied, so it cannot be collected twice");

        copy.getOrCreate(QUEST).setCount("logs", 10);
        copy.getOrCreate(QUEST).setCompletedAt(123L);
        copy.getOrCreate(QUEST).setCompletions(1);
        copy.getOrCreate(QUEST).setClaimed(true);
        copy.getOrCreate(Identifier.parse("pack:line/other")).setAccepted(true);
        copy.pinned().clear();
        copy.stages().add("pack:steel_age");
        copy.resetAll();

        // Leaving playtest drops the sandbox; the real record is exactly as it was.
        assertEquals(before, snapshot(real));
        assertEquals(3, real.get(QUEST).count("logs"));
        assertFalse(real.get(QUEST).isCompleted());
        assertEquals(1, real.inbox().size());
    }

    @Test
    void freshSandboxIsEmptyButKeepsTheTeam() {
        PlayerQuestData real = real();
        PlayerQuestData fresh = Playtest.Sandbox.of(real, true).data();
        assertTrue(fresh.get(QUEST).isEmpty());
        assertTrue(fresh.stages().isEmpty());
        assertTrue(fresh.pinned().isEmpty());
        assertEquals("party/abc", fresh.team());
        assertTrue(fresh.receivedBook());
    }

    @Test
    void sharedHoldersAreCopiedOnFirstUse() {
        PlayerQuestData realTeam = new PlayerQuestData();
        realTeam.getOrCreate(TEAM_QUEST).setCount("ore", 4);
        Playtest.Sandbox sandbox = Playtest.Sandbox.of(new PlayerQuestData(), false);
        int[] reads = {0};
        PlayerQuestData holder = sandbox.holder("team/abc", () -> {
            reads[0]++;
            return Optional.of(realTeam);
        });
        assertNotSame(realTeam, holder);
        assertSame(holder, sandbox.holder("team/abc", Optional::empty), "The copy is kept for the session");
        assertEquals(1, reads[0]);

        PlayerQuestData member = sandbox.data().routed(quest -> quest.equals(TEAM_QUEST) ? holder : null);
        member.getOrCreate(TEAM_QUEST).setCount("ore", 9);
        member.reset(TEAM_QUEST);
        assertEquals(4, realTeam.get(TEAM_QUEST).count("ore"), "Team progress is untouched by sandbox changes");

        PlayerQuestData missing = Playtest.Sandbox.of(new PlayerQuestData(), false).holder("server", Optional::empty);
        assertTrue(missing.get(TEAM_QUEST).isEmpty());
    }

    @Test
    void copyIsDeep() {
        PlayerQuestData real = real();
        PlayerQuestData copy = real.copy();
        assertEquals(snapshot(real), snapshot(copy));
        copy.getOrCreate(QUEST).setCount("logs", 1);
        copy.personal().put(QUEST, new QuestProgress());
        assertEquals(3, real.get(QUEST).count("logs"));
        assertTrue(real.personal().isEmpty());
    }
}
