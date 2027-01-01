package com.daqem.questlines.book.parse;

import com.daqem.questlines.book.BookProblem;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.objective.SubmitFluidObjective;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SubmitFluidParseTest {

    private final Map<Identifier, JsonObject> files = new LinkedHashMap<>();

    private void file(String path, String json) {
        files.put(Identifier.fromNamespaceAndPath("pack", path), JsonParser.parseString(json).getAsJsonObject());
    }

    private QuestBook parse() {
        return new BookParser(JsonOps.INSTANCE).parse(files);
    }

    private static List<BookProblem> errors(QuestBook book) {
        return book.problems().stream().filter(BookProblem::error).toList();
    }

    @Test
    void parsesAmountsInMillibucketsOrBuckets() {
        file("line/tanks", """
                {
                  "objectives": [
                    { "type": "submit_fluid", "id": "default", "fluid": "minecraft:water" },
                    { "type": "submit_fluid", "id": "buckets", "fluid": "minecraft:lava", "buckets": 3 },
                    { "type": "submit_fluid", "id": "mb", "fluid": "#minecraft:water", "amount": 250 }
                  ]
                }
                """);
        QuestBook book = parse();
        assertTrue(errors(book).isEmpty(), () -> book.problems().toString());
        Quest quest = book.quest(Identifier.fromNamespaceAndPath("pack", "line/tanks"));

        SubmitFluidObjective byDefault = (SubmitFluidObjective) quest.objective("default");
        assertEquals(1000, byDefault.count());
        assertSame(Fluids.WATER, byDefault.fluid().fluid());

        SubmitFluidObjective buckets = (SubmitFluidObjective) quest.objective("buckets");
        assertEquals(3000, buckets.count());
        assertSame(Fluids.LAVA, buckets.fluid().fluid());

        SubmitFluidObjective mb = (SubmitFluidObjective) quest.objective("mb");
        assertEquals(250, mb.count());
        assertNull(mb.fluid().fluid());
        // Tags are not bound in a plain bootstrap; tag matching is covered by the in-game tests.
        assertEquals("#minecraft:water", mb.fluid().serialize());
    }

    @Test
    void unknownFluidIsAProblem() {
        file("line/bad", """
                { "objectives": [ { "type": "submit_fluid", "id": "x", "fluid": "minecraft:milk_shake" } ] }
                """);
        QuestBook book = parse();
        assertFalse(errors(book).isEmpty());
        assertTrue(errors(book).toString().contains("milk_shake"), () -> errors(book).toString());
    }

    @Test
    void amountFormatting() {
        assertEquals("questlines.objective.fluid_bucket", key(SubmitFluidObjective.formatAmount(1000)));
        assertEquals("questlines.objective.fluid_buckets", key(SubmitFluidObjective.formatAmount(4000)));
        assertEquals("questlines.objective.fluid_millibuckets", key(SubmitFluidObjective.formatAmount(1500)));
    }

    private static String key(Component component) {
        return ((TranslatableContents) component.getContents()).getKey();
    }
}
