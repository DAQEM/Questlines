package com.daqem.questlines.integration.arc;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static com.daqem.questlines.support.TestQuests.id;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FailQuestRewardTest {

    private final FailQuestReward.Serializer serializer = new FailQuestReward.Serializer();

    @Test
    void readsTheQuestFromJsonAndTheNetwork() {
        FailQuestReward reward = serializer.fromJson(JsonParser.parseString("{\"quest\":\"test:timed\"}").getAsJsonObject(), 0.25, 7);
        FailQuestReward copy = ArcRewardNetwork.roundTrip(serializer, reward);
        assertArrayEquals(ArcRewardNetwork.write(serializer, new FailQuestReward(0.25, 7, id("timed"))),
                ArcRewardNetwork.write(serializer, copy));
        assertSame(QuestlinesArc.FAIL_QUEST, copy.getType());
    }

    @Test
    void needsAQuest() {
        assertThrows(RuntimeException.class, () -> serializer.fromJson(JsonParser.parseString("{}").getAsJsonObject(), 1, 0));
    }
}
