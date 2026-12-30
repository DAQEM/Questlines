package com.daqem.questlines.client.gui.packmaker;

import com.daqem.questlines.network.ClientboundPackmakerPacket;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StatsOverlayTest {

    private static ClientboundPackmakerPacket.QuestStat stats(int unlocked, double rate, double medianTicks) {
        return new ClientboundPackmakerPacket.QuestStat(unlocked, 0, 0, rate, medianTicks, 0);
    }

    @Test
    void labelShowsTheCompletionRateAndMedianTime() {
        assertEquals("75% · 4m 12s", StatsOverlay.label(stats(8, 0.75, 252 * 20)));
        assertEquals("33% · 45s", StatsOverlay.label(stats(3, 0.333, 45 * 20)));
        assertEquals("100% · 2h 5m", StatsOverlay.label(stats(1, 1.0, (2 * 3600 + 5 * 60) * 20)));
    }

    @Test
    void labelLeavesOutTheTimeWithoutAMedian() {
        assertEquals("0%", StatsOverlay.label(stats(4, 0.0, -1)));
        assertEquals("50%", StatsOverlay.label(stats(2, 0.5, -1)));
    }

    @Test
    void labelIsADashWithoutData() {
        assertEquals("–", StatsOverlay.label(null));
        assertEquals("–", StatsOverlay.label(stats(0, 0.9, 100)), "nobody has unlocked the quest yet");
    }
}
