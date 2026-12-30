package com.daqem.questlines.book.parse;

import com.daqem.questlines.book.AcceptMode;
import com.daqem.questlines.book.ClaimMode;
import com.daqem.questlines.book.ObjectiveOrder;
import com.daqem.questlines.book.QuestDefaults;
import com.daqem.questlines.book.QuestShape;
import com.daqem.questlines.book.Visibility;
import com.daqem.questlines.book.ProgressScope;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class QuestDefaultsParserTest {

    private static final ParseContext CONTEXT = new ParseContext(JsonOps.INSTANCE, Identifier.parse("pack:book"));

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    @Test
    void anEmptyObjectKeepsTheBase() {
        QuestDefaults base = new QuestDefaults(QuestShape.SQUARE, 2.0F, Visibility.NEVER, ClaimMode.AUTO, true,
                ObjectiveOrder.SEQUENTIAL, AcceptMode.AUTO, true, ProgressScope.TEAM);
        assertEquals(base, QuestDefaultsParser.parse(CONTEXT, new JsonObject(), base));
        assertEquals(QuestDefaults.DEFAULT, QuestDefaultsParser.parse(CONTEXT, new JsonObject(), QuestDefaults.DEFAULT));
    }

    @Test
    void everyFieldOverridesTheBase() {
        QuestDefaults parsed = QuestDefaultsParser.parse(CONTEXT, json("""
                { "shape": "diamond", "size": 1.5, "visibility": "unlocked", "claim": "auto_silent",
                  "hide_details_until_unlocked": true, "objectives_order": "sequential",
                  "progress_before_unlock": true, "scope": "server" }"""), QuestDefaults.DEFAULT);
        assertEquals(QuestShape.DIAMOND, parsed.shape());
        assertEquals(1.5F, parsed.size());
        assertEquals(Visibility.UNLOCKED, parsed.visibility());
        assertEquals(ClaimMode.AUTO_SILENT, parsed.claim());
        assertTrue(parsed.hideDetailsUntilUnlocked());
        assertEquals(ObjectiveOrder.SEQUENTIAL, parsed.objectivesOrder());
        assertEquals(AcceptMode.AUTO, parsed.accept());
        assertTrue(parsed.progressBeforeUnlock());
        assertEquals(ProgressScope.SERVER, parsed.scope());
    }

    @Test
    void onlyTheGivenFieldsChange() {
        QuestDefaults parsed = QuestDefaultsParser.parse(CONTEXT, json("{ \"shape\": \"HEXAGON\" }"), QuestDefaults.DEFAULT);
        assertEquals(new QuestDefaults(QuestShape.HEXAGON, 1.0F, Visibility.ALWAYS, ClaimMode.MANUAL, false,
                ObjectiveOrder.ANY, AcceptMode.AUTO, false, ProgressScope.PLAYER), parsed);
    }

    @Test
    void visibilityAcceptsItsOlderNameWithAWarningButPrefersTheNewOne() {
        List<String> warnings = new ArrayList<>();
        ParseContext context = new ParseContext(JsonOps.INSTANCE, Identifier.parse("pack:book"), Map.of(), key -> false,
                (field, message) -> warnings.add(field + ": " + message));
        assertEquals(Visibility.COMPLETED, QuestDefaultsParser.parse(context, json("{ \"visible\": \"completed\" }"), QuestDefaults.DEFAULT).visibility());
        assertEquals(List.of("visible: 'visible' is deprecated, use 'visibility'"), warnings);
        assertEquals(Visibility.NEVER, QuestDefaultsParser.parse(context,
                json("{ \"visibility\": \"never\", \"visible\": \"completed\" }"), QuestDefaults.DEFAULT).visibility());
        assertEquals(1, warnings.size(), "The older name is not read when the new one is set");
    }

    @Test
    void invalidValuesThrow() {
        JsonParseException shape = assertThrows(JsonParseException.class,
                () -> QuestDefaultsParser.parse(CONTEXT, json("{ \"shape\": \"star\" }"), QuestDefaults.DEFAULT));
        assertEquals("'shape' must be circle, square, diamond or hexagon, not 'star'", shape.getMessage());
        JsonParseException scope = assertThrows(JsonParseException.class,
                () -> QuestDefaultsParser.parse(CONTEXT, json("{ \"scope\": \"guild\" }"), QuestDefaults.DEFAULT));
        assertEquals("'scope' must be player, team or server, not 'guild'", scope.getMessage());
        assertThrows(JsonParseException.class, () -> QuestDefaultsParser.parse(CONTEXT, json("{ \"size\": \"big\" }"), QuestDefaults.DEFAULT));
    }
}
