package com.daqem.questlines.integration.arc;

import com.daqem.questlines.book.objective.CountMode;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static com.daqem.questlines.support.TestQuests.id;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ObjectiveProgressRewardTest {

    private final ObjectiveProgressReward.Serializer serializer = new ObjectiveProgressReward.Serializer();
    private final UUID player = UUID.randomUUID();

    @AfterEach
    void forgetDistances() {
        ObjectiveProgressReward.clearAll();
    }

    private static ObjectiveProgressReward walk(String quest) {
        return new ObjectiveProgressReward(1, 0, id(quest), "walk", CountMode.DISTANCE);
    }

    @Test
    void countsOccurrencesUnlessToldOtherwise() {
        ObjectiveProgressReward reward = serializer.fromJson(JsonParser.parseString("{\"quest\":\"test:q\",\"objective\":\"kill\"}")
                .getAsJsonObject(), 1, 0);
        assertArrayEquals(ArcRewardNetwork.write(serializer, new ObjectiveProgressReward(1, 0, id("q"), "kill", CountMode.OCCURRENCES)),
                ArcRewardNetwork.write(serializer, reward));
        assertSame(QuestlinesArc.OBJECTIVE_PROGRESS, reward.getType());
    }

    @Test
    void readsTheCountModeAndKeepsItOverTheNetwork() {
        for (CountMode mode : CountMode.values()) {
            ObjectiveProgressReward reward = serializer.fromJson(JsonParser.parseString(
                    "{\"quest\":\"test:q\",\"objective\":\"o\",\"count_mode\":\"" + mode.name().toLowerCase() + "\"}").getAsJsonObject(), 0.5, 1);
            ObjectiveProgressReward copy = ArcRewardNetwork.roundTrip(serializer, reward);
            assertArrayEquals(ArcRewardNetwork.write(serializer, new ObjectiveProgressReward(0.5, 1, id("q"), "o", mode)),
                    ArcRewardNetwork.write(serializer, copy));
        }
        assertThrows(JsonParseException.class, () -> serializer.fromJson(JsonParser.parseString(
                "{\"quest\":\"test:q\",\"objective\":\"o\",\"count_mode\":\"sometimes\"}").getAsJsonObject(), 1, 0));
    }

    @Test
    void distanceStartsFromTheFirstReadingAndCountsWholeBlocks() {
        ObjectiveProgressReward reward = walk("q");
        assertEquals(0, reward.distanceBlocks(player, 5_000.0), "The first reading is the baseline");
        assertEquals(0, reward.distanceBlocks(player, 5_099.0), "Less than a block");
        assertEquals(2, reward.distanceBlocks(player, 5_250.0));
        assertEquals(1, reward.distanceBlocks(player, 5_350.0), "The 50 cm left over still count");
        assertEquals(0, reward.distanceBlocks(player, null));
        assertEquals(0, reward.distanceBlocks(player, -1.0));
    }

    @Test
    void aStatResetCountsFromZero() {
        ObjectiveProgressReward reward = walk("q");
        reward.distanceBlocks(player, 10_000.0);
        assertEquals(3, reward.distanceBlocks(player, 300.0));
    }

    @Test
    void clearingAQuestOrPlayerTakesANewBaseline() {
        ObjectiveProgressReward first = walk("first");
        ObjectiveProgressReward second = walk("second");
        first.distanceBlocks(player, 0.0);
        second.distanceBlocks(player, 0.0);

        ObjectiveProgressReward.clearQuest(player, id("first"));
        assertEquals(0, first.distanceBlocks(player, 1_000.0), "A reset quest starts over from the current distance");
        assertEquals(10, second.distanceBlocks(player, 1_000.0), "Other quests keep their baseline");

        ObjectiveProgressReward.clearPlayer(player);
        assertEquals(0, second.distanceBlocks(player, 2_000.0));
        assertEquals(0, first.distanceBlocks(player, 2_000.0));
        assertEquals(1, first.distanceBlocks(player, 2_100.0));

        UUID other = UUID.randomUUID();
        assertEquals(0, first.distanceBlocks(other, 2_100.0), "Each player has their own baseline");
    }
}
