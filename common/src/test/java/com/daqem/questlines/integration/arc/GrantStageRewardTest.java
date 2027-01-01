package com.daqem.questlines.integration.arc;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class GrantStageRewardTest {

    private final GrantStageReward.Serializer serializer = new GrantStageReward.Serializer();

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    @Test
    void addsAPlayerStageByDefault() {
        GrantStageReward reward = serializer.fromJson(json("{\"stage\":\"iron_age\"}"), 1, 0);
        assertArrayEquals(ArcRewardNetwork.write(serializer, new GrantStageReward(1, 0, "iron_age", false, false)),
                ArcRewardNetwork.write(serializer, reward));
        assertArrayEquals(ArcRewardNetwork.write(serializer, new GrantStageReward(1, 0, "iron_age", false)),
                ArcRewardNetwork.write(serializer, reward), "The short constructor grants a player stage");
    }

    @Test
    void readsRemoveAndTeamAndKeepsThemOverTheNetwork() {
        GrantStageReward reward = serializer.fromJson(json("{\"stage\":\"pack:boss/done\",\"remove\":true,\"team\":true}"), 0.5, 2);
        GrantStageReward copy = ArcRewardNetwork.roundTrip(serializer, reward);
        assertArrayEquals(ArcRewardNetwork.write(serializer, new GrantStageReward(0.5, 2, "pack:boss/done", true, true)),
                ArcRewardNetwork.write(serializer, copy));
        assertSame(QuestlinesArc.GRANT_STAGE, copy.getType());
    }

    @Test
    void rejectsInvalidStageNames() {
        JsonParseException error = assertThrows(JsonParseException.class, () -> serializer.fromJson(json("{\"stage\":\"Iron Age\"}"), 1, 0));
        assertEquals("Invalid stage 'Iron Age'", error.getMessage());
        assertThrows(RuntimeException.class, () -> serializer.fromJson(json("{}"), 1, 0));
    }

    @Test
    void describesTheStage() {
        TranslatableContents contents = (TranslatableContents) new GrantStageReward(1, 0, "iron_age", false).getDescription().getContents();
        assertEquals("iron_age", contents.getArgs()[0]);
    }
}
