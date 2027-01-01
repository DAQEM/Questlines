package com.daqem.questlines.network;

import com.daqem.questlines.progress.QuestStats;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.daqem.questlines.support.TestQuests.id;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** How {@link ClientboundPackmakerPacket.QuestStat} summarises a quest's stats for the editor overlay. */
class QuestStatTest {

    @Test
    void summarisesAQuestForTheOverlay() {
        Identifier quest = id("q");
        QuestStats stats = new QuestStats();
        List<UUID> players = List.of(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID());
        players.forEach(player -> stats.unlocked(player, quest, 0));
        stats.completed(players.get(0), quest, 100, true);
        stats.completed(players.get(1), quest, 300, true);
        stats.completed(players.get(0), quest, 900, false);

        ClientboundPackmakerPacket.QuestStat stat = ClientboundPackmakerPacket.QuestStat.of(stats.get(quest));
        assertEquals(3, stat.unlocked());
        assertEquals(2, stat.completed());
        assertEquals(3, stat.completions());
        assertEquals(2.0 / 3.0, stat.rate(), 1e-9);
        assertEquals(200.0, stat.median());
        assertEquals(2, stat.samples(), "Repeats add no unlock-to-complete sample");
        assertEquals(new ClientboundPackmakerPacket.Stats(true, Map.of(quest, stat)), ClientboundPackmakerPacket.Stats.of(true, stats));
    }

    @Test
    void anEmptyEntryHasNoRateOrMedian() {
        ClientboundPackmakerPacket.QuestStat stat = ClientboundPackmakerPacket.QuestStat.of(new QuestStats.Entry());
        assertEquals(new ClientboundPackmakerPacket.QuestStat(0, 0, 0, 0.0, -1.0, 0), stat);
    }
}
