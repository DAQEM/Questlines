package com.daqem.questlines.integration.arc;

import com.daqem.arc.api.definition.ArcField;
import com.daqem.arc.api.definition.ArcFields;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UnlockQuestRewardTest {

    @Test
    void declaresTheQuestFieldForTheEditorAndSchema() {
        ArcFields<UnlockQuestReward> fields = new ArcFields<>();
        new UnlockQuestReward.Serializer().define(fields);
        List<ArcField> descriptors = fields.descriptors();
        assertEquals(1, descriptors.size());
        ArcField quest = descriptors.getFirst();
        assertEquals("quest", quest.name());
        assertEquals(ArcField.Type.IDENTIFIER, quest.type());
        assertTrue(quest.required());
        assertEquals("questlines.arc.field.quest", quest.labelKey());
    }

    @Test
    void readsTheQuestFromJson() {
        JsonObject json = JsonParser.parseString("{\"type\":\"questlines:unlock_quest\",\"quest\":\"test:intro/welcome\"}").getAsJsonObject();
        UnlockQuestReward reward = new UnlockQuestReward.Serializer().fromJson(json, 100, 1);
        assertEquals(Identifier.parse("test:intro/welcome"), reward.questId());
    }

    @Test
    void rejectsAMissingQuest() {
        JsonObject json = JsonParser.parseString("{\"type\":\"questlines:unlock_quest\"}").getAsJsonObject();
        assertThrows(RuntimeException.class, () -> new UnlockQuestReward.Serializer().fromJson(json, 100, 1));
    }
}
