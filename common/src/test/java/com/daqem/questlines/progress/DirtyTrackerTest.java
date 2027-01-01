package com.daqem.questlines.progress;

import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DirtyTrackerTest {

    private static Tag encode(PlayerQuestData data) {
        return PlayerQuestData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
    }

    @Test
    void onlyChangedPlayersAreDirty() {
        DirtyTracker<UUID> tracker = new DirtyTracker<>();
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();
        PlayerQuestData aliceData = new PlayerQuestData();
        PlayerQuestData bobData = new PlayerQuestData();
        tracker.baseline(alice, encode(aliceData));
        tracker.baseline(bob, encode(bobData));

        // An autosave with nothing changed writes nothing.
        assertFalse(tracker.changed(alice, encode(aliceData)));
        assertFalse(tracker.changed(bob, encode(bobData)));

        aliceData.getOrCreate(Identifier.fromNamespaceAndPath("test", "quest")).setCount("o", 3);
        assertTrue(tracker.changed(alice, encode(aliceData)));
        assertFalse(tracker.changed(bob, encode(bobData)));
        // Saved once, clean again.
        assertFalse(tracker.changed(alice, encode(aliceData)));

        bobData.pinned().add(Identifier.fromNamespaceAndPath("test", "quest"));
        assertTrue(tracker.changed(bob, encode(bobData)));
    }

    @Test
    void unknownPlayersCountAsChanged() {
        DirtyTracker<UUID> tracker = new DirtyTracker<>();
        UUID carol = UUID.randomUUID();
        assertTrue(tracker.changed(carol, encode(new PlayerQuestData())));
        tracker.forget(carol);
        assertEquals(0, tracker.size());
        assertTrue(tracker.changed(carol, encode(new PlayerQuestData())));
    }
}
