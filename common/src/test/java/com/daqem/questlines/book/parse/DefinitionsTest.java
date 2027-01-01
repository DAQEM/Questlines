package com.daqem.questlines.book.parse;

import com.daqem.questlines.api.EditableType;
import com.daqem.questlines.book.ClaimMode;
import com.daqem.questlines.book.QuestShape;
import com.daqem.questlines.book.Visibility;
import com.daqem.questlines.book.objective.CountMode;
import com.daqem.questlines.book.objective.EventPreset;
import com.daqem.questlines.book.reward.RewardScope;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class DefinitionsTest {

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    @Test
    void theCatalogHoldsEveryRegisteredType() {
        JsonObject catalog = Definitions.catalog();
        assertTrue(catalog.getAsJsonObject("OBJECTIVE").keySet().containsAll(EventPreset.all().keySet()));
        assertEquals(ObjectiveTypes.types().keySet(), catalog.getAsJsonObject(Definitions.Kind.OBJECTIVE.name()).keySet());
        assertEquals(RewardTypes.types().keySet(), catalog.getAsJsonObject(Definitions.Kind.REWARD.name()).keySet());
        for (Definitions.Kind kind : Definitions.Kind.values()) {
            assertTrue(catalog.has(kind.name()), kind::name);
        }
        assertTrue(Definitions.schema().getAsJsonObject("$defs").has("DECORATION"));
    }

    @Test
    void documentsAreCheckedAgainstTheirFields() {
        var ctx = new ParseContext(JsonOps.INSTANCE, Identifier.parse("pack:test"));
        JsonObject jump = json("{\"type\":\"jump\",\"count\":0}");
        assertThrows(RuntimeException.class, () -> Definitions.check(ctx, Definitions.Kind.OBJECTIVE, "jump", jump));
        jump.addProperty("count", 3);
        assertSame(jump, Definitions.check(ctx, Definitions.Kind.OBJECTIVE, "jump", jump));
        assertThrows(RuntimeException.class, () -> Definitions.check(ctx, Definitions.Kind.DECORATION, "sparkle", new JsonObject()));
    }

    @Test
    void choicesComeFromTheEnums() {
        JsonObject quest = Definitions.catalog().getAsJsonObject("QUEST").getAsJsonObject("quest");
        assertEquals(choices(QuestShape.values()), quest.getAsJsonObject("shape").getAsJsonArray("enum"));
        assertEquals(choices(Visibility.values()), quest.getAsJsonObject("visibility").getAsJsonArray("enum"));
        assertEquals(choices(ClaimMode.values()), quest.getAsJsonObject("claim").getAsJsonArray("enum"));
        assertFalse(quest.has("visible"), "Only the current name of a field is offered");
        JsonObject item = Definitions.catalog().getAsJsonObject("REWARD").getAsJsonObject("item");
        assertEquals(choices(RewardScope.Kind.values()), item.getAsJsonObject("reward_scope").getAsJsonArray("enum"));
        JsonObject jump = Definitions.catalog().getAsJsonObject("OBJECTIVE").getAsJsonObject("jump");
        assertEquals(choices(CountMode.values()), jump.getAsJsonObject("count_mode").getAsJsonArray("enum"));
    }

    @Test
    void otherNamesOfAFieldAreDocumentedAndReadAsTheField() {
        JsonObject quest = Definitions.catalog().getAsJsonObject("QUEST").getAsJsonObject("quest");
        assertEquals("[\"visible\"]", quest.getAsJsonObject("visibility").get("x-deprecated-aliases").toString());
        JsonObject lootTable = Definitions.catalog().getAsJsonObject("REWARD").getAsJsonObject("loot_table");
        assertEquals("[\"table\"]", lootTable.getAsJsonObject("loot_table").get("x-aliases").toString());
        assertFalse(Definitions.catalog().getAsJsonObject("REWARD").getAsJsonObject("stage").has("server"),
                "The stage reward only offers 'scope'");

        List<String> warnings = new ArrayList<>();
        var ctx = new ParseContext(JsonOps.INSTANCE, Identifier.parse("pack:test"), Map.of(), key -> false,
                (field, message) -> warnings.add(field + ": " + message));
        JsonObject source = json("{\"visible\":\"never\",\"title\":\"x\"}");
        JsonObject read = Definitions.check(ctx, Definitions.Kind.QUEST, "quest", source);
        assertEquals("never", read.get("visibility").getAsString());
        assertFalse(source.has("visibility"), "The source document is left as written");
        assertEquals(List.of("visible: 'visible' is deprecated, use 'visibility'"), warnings);

        JsonObject toast = Definitions.canonical(Definitions.Kind.REWARD, "toast", json("{\"toast_title\":\"A\",\"subtitle\":\"B\",\"message\":\"C\"}"));
        assertEquals("A", toast.get("header").getAsString());
        assertEquals("C", toast.get("message").getAsString(), "The field's own name wins over another name");
    }

    @Test
    void specificationsReadNamesAliasesAndHints() {
        EditableType type = EditableType.of("table/old/~older:positive kind:a|b block:block list:list");
        EditableType.Field table = type.fields().getFirst();
        assertEquals("table", table.name());
        assertEquals(List.of("old"), table.aliases());
        assertEquals(List.of("older"), table.deprecatedAliases());
        assertEquals("{\"minimum\":1,\"type\":\"integer\"}", table.schema().toString());
        assertEquals("{\"enum\":[\"a\",\"b\"]}", type.fields().get(1).schema().toString());
        assertEquals("{\"x-picker\":\"block\"}", type.fields().get(2).schema().toString());
        assertTrue(type.validate(json("{\"table\":2,\"list\":[]}")).isSuccess());
        assertTrue(type.validate(json("{\"table\":0}")).isError());
        assertTrue(type.validate(json("{\"list\":{}}")).isError());
        assertEquals(List.of("block", "kind", "list", "table"),
                type.with(EditableType.of("block:item list")).fields().stream().map(EditableType.Field::name).sorted().toList(),
                "Shared fields a type declares itself are not added twice");
    }

    private static JsonArray choices(Enum<?>[] values) {
        JsonArray array = new JsonArray();
        for (Enum<?> value : values) {
            array.add(value.name().toLowerCase(Locale.ROOT));
        }
        return array;
    }
}
