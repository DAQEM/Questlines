package com.daqem.questlines.book.parse;

import com.daqem.questlines.book.BookProblem;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.Waypoint;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The quest {@code waypoint} field and the waypoints that {@code in_area} objectives add. */
class WaypointParseTest {

    private final Map<Identifier, JsonObject> files = new LinkedHashMap<>();

    private void file(String path, String json) {
        files.put(Identifier.fromNamespaceAndPath("pack", path), JsonParser.parseString(json).getAsJsonObject());
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("pack", path);
    }

    private QuestBook parse() {
        return new BookParser(JsonOps.INSTANCE).parse(files);
    }

    @Test
    void parsesShortAndFullWaypointForms() {
        file("line/short", "{\"waypoint\": [10.7, 64, -3.2]}");
        file("line/text", "{\"waypoint\": \"1, 2 3\"}");
        file("line/full", """
                { "waypoint": { "pos": [100, 70, 200], "dimension": "minecraft:the_nether", "name": "Fortress" } }
                """);
        file("line/xyz", "{\"waypoint\": {\"x\": 1, \"y\": 2, \"z\": 3}}");
        QuestBook book = parse();
        assertTrue(book.problems().stream().noneMatch(BookProblem::error), () -> book.problems().toString());

        Waypoint shortForm = book.quest(id("line/short")).waypoint();
        assertEquals(new Waypoint(10, 64, -4, null, null), shortForm);
        assertEquals("10 64 -4", shortForm.coordinates());
        assertEquals(new Waypoint(1, 2, 3, null, null), book.quest(id("line/text")).waypoint());

        Waypoint full = book.quest(id("line/full")).waypoint();
        assertEquals(100, full.x());
        assertEquals(Identifier.withDefaultNamespace("the_nether"), full.dimension());
        assertEquals("Fortress", full.name().getString());
        assertEquals(new Waypoint(1, 2, 3, null, null), book.quest(id("line/xyz")).waypoint());
    }

    @Test
    void badWaypointIsAProblemNotACrash() {
        file("line/bad", "{\"waypoint\": [1, 2]}");
        file("line/words", "{\"waypoint\": \"north of spawn\"}");
        file("line/fine", "{}");
        QuestBook book = parse();
        assertEquals(2, book.problems().stream().filter(BookProblem::error).count(), () -> book.problems().toString());
        assertNull(book.quest(id("line/fine")).waypoint());
    }

    @Test
    void areaObjectivesAddTheirCenterAfterTheQuestWaypoint() {
        file("line/explore", """
                {
                  "waypoint": [0, 64, 0],
                  "objectives": [
                    { "type": "in_area", "id": "box", "min": [0, 60, 0], "max": [10, 70, 10], "dimension": "minecraft:overworld" },
                    { "type": "in_area", "id": "sphere", "center": [-20, 65, 5], "radius": 4 }
                  ]
                }
                """);
        file("line/plain", "{}");
        QuestBook book = parse();
        assertTrue(book.problems().stream().noneMatch(BookProblem::error), () -> book.problems().toString());
        List<Waypoint> waypoints = book.quest(id("line/explore")).waypoints();
        assertEquals(3, waypoints.size());
        assertEquals("0 64 0", waypoints.get(0).coordinates());
        assertEquals("5 65 5", waypoints.get(1).coordinates());
        assertEquals(Identifier.withDefaultNamespace("overworld"), waypoints.get(1).dimension());
        assertNull(waypoints.get(1).name());
        assertEquals("-20 65 5", waypoints.get(2).coordinates());
        Quest plain = book.quest(id("line/plain"));
        assertTrue(plain.waypoints().isEmpty());
    }
}
