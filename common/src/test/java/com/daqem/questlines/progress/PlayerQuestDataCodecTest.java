package com.daqem.questlines.progress;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlayerQuestDataCodecTest {

    private static final Identifier A = Identifier.fromNamespaceAndPath("pack", "line/a");
    private static final Identifier B = Identifier.fromNamespaceAndPath("pack", "line/b");
    private static final Identifier GONE = Identifier.fromNamespaceAndPath("pack", "removed/quest");

    private static JsonElement encode(PlayerQuestData data) {
        return PlayerQuestData.CODEC.encodeStart(JsonOps.INSTANCE, data).getOrThrow();
    }

    private static PlayerQuestData decode(JsonElement json) {
        return PlayerQuestData.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
    }

    @Test
    void adminLocksRoundTripAndSurviveResets() {
        PlayerQuestData data = new PlayerQuestData();
        data.locked().add(A);
        data.setRewardsFrozen(true);
        PlayerQuestData decoded = decode(encode(data));
        assertTrue(decoded.isLocked(A));
        assertFalse(decoded.isLocked(B));
        assertTrue(decoded.rewardsFrozen());
        assertFalse(decoded.progressLocked());
        decoded.setProgressLocked(true);
        assertTrue(decode(encode(decoded)).isLocked(B));
        decoded.resetAll();
        assertTrue(decoded.isLocked(A) && decoded.rewardsFrozen());
    }

    @Test
    void dataWithoutLocksHasNoLockFields() {
        JsonObject json = encode(new PlayerQuestData()).getAsJsonObject();
        assertFalse(json.has("locked") && json.getAsJsonArray("locked").size() > 0);
        assertFalse(decode(json).rewardsFrozen());
    }

    @Test
    void roundTrip() {
        PlayerQuestData data = new PlayerQuestData();
        QuestProgress a = data.getOrCreate(A);
        a.setCount("logs", 3);
        a.setCount("sticks", 2);
        a.setCompletedAt(1234567890123L);
        a.setClaimed(true);
        data.getOrCreate(B).setCount("kill", 1);
        data.getOrCreate(GONE).setCount("x", 7);
        data.pinned().add(B);
        data.pinned().add(A);

        PlayerQuestData decoded = decode(encode(data));

        QuestProgress decodedA = decoded.get(A);
        assertEquals(Map.of("logs", 3, "sticks", 2), decodedA.counts());
        assertEquals(1234567890123L, decodedA.completedAt());
        assertTrue(decodedA.isCompleted());
        assertTrue(decodedA.isClaimed());
        QuestProgress decodedB = decoded.get(B);
        assertEquals(1, decodedB.count("kill"));
        assertFalse(decodedB.isCompleted());
        assertFalse(decodedB.isClaimed());
        // Progress for quests that are not in the book is kept.
        assertEquals(7, decoded.get(GONE).count("x"));
        // Pin order is preserved.
        assertEquals(List.of(B, A), List.copyOf(decoded.pinned()));
    }

    @Test
    void decodedDataIsMutable() {
        PlayerQuestData data = new PlayerQuestData();
        data.getOrCreate(A).setCount("logs", 1);
        PlayerQuestData decoded = decode(encode(data));
        decoded.getOrCreate(A).setCount("logs", 2);
        decoded.getOrCreate(B).setCompletedAt(5L);
        decoded.pinned().add(B);
        assertEquals(2, decoded.get(A).count("logs"));
        assertTrue(decoded.get(B).isCompleted());
    }

    @Test
    void emptyJsonDecodesToEmptyData() {
        PlayerQuestData decoded = decode(new JsonObject());
        assertTrue(decoded.get(A).isEmpty());
        assertTrue(decoded.pinned().isEmpty());
    }

    @Test
    void defaultsAreOmittedWhenEncoding() {
        PlayerQuestData data = new PlayerQuestData();
        data.getOrCreate(A).setCount("logs", 1);
        JsonObject progress = encode(data).getAsJsonObject().getAsJsonObject("quests").getAsJsonObject(A.toString());
        assertEquals(JsonParser.parseString("{\"objectives\": {\"logs\": 1}}"), progress);
    }

    @Test
    void cleanUpDropsEmptyProgress() {
        PlayerQuestData data = new PlayerQuestData();
        data.getOrCreate(A);
        data.getOrCreate(B).setCount("kill", 1);
        data.getOrCreate(B).setCount("kill", 0);
        data.getOrCreate(GONE).setClaimed(true);
        data.cleanUp();
        JsonObject quests = encode(data).getAsJsonObject().getAsJsonObject("quests");
        assertEquals(1, quests.size());
        assertTrue(quests.has(GONE.toString()));
    }

    @Test
    void resetRemovesProgress() {
        PlayerQuestData data = new PlayerQuestData();
        data.getOrCreate(A).setCompletedAt(1L);
        data.getOrCreate(B).setCompletedAt(1L);
        data.reset(A);
        assertFalse(data.get(A).isCompleted());
        assertTrue(data.get(B).isCompleted());
        data.resetAll();
        assertFalse(data.get(B).isCompleted());
    }

    @Test
    void getDoesNotStoreProgress() {
        PlayerQuestData data = new PlayerQuestData();
        data.get(A).setCount("logs", 5);
        assertEquals(0, data.get(A).count("logs"));
    }
}
