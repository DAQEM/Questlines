package com.daqem.questlines.integration.arc;

import com.daqem.arc.data.ActionData;
import com.daqem.arc.api.action.data.IActionDataType;
import com.daqem.questlines.book.objective.ComponentMatch;
import com.daqem.questlines.support.TestBuffers;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.ItemStack;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static com.daqem.questlines.support.TestQuests.id;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ItemComponentsConditionTest {

    private static final String OBJECTIVE = """
            {"type": "craft_item", "item": "minecraft:diamond_sword", "count": 2,
             "components": {"minecraft:custom_name": "Excalibur"},
             "predicates": {"minecraft:damage": {"durability": {"min": 5}}}}""";

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    @Test
    void keepsOnlyComponentsAndPredicatesOfTheObjective() {
        JsonObject condition = ItemComponentsCondition.json(json(OBJECTIVE));
        assertEquals(json("""
                {"type": "questlines:item_components",
                 "components": {"minecraft:custom_name": "Excalibur"},
                 "predicates": {"minecraft:damage": {"durability": {"min": 5}}}}"""), condition);

        assertEquals(json("{\"type\": \"questlines:item_components\"}"), ItemComponentsCondition.json(json("{\"item\":\"minecraft:stone\"}")));
    }

    @Test
    void theConditionJsonIsACopy() {
        JsonObject objective = json(OBJECTIVE);
        JsonObject condition = ItemComponentsCondition.json(objective);
        objective.getAsJsonObject("components").addProperty("minecraft:rarity", "epic");
        assertFalse(condition.getAsJsonObject("components").has("minecraft:rarity"));
    }

    @Test
    void readsItsMatchFromJsonAndTheNetwork() {
        JsonObject condition = json("{\"type\":\"questlines:item_components\",\"components\":{\"minecraft:custom_name\":\"Excalibur\"}}");
        ItemComponentsCondition.Serializer serializer = new ItemComponentsCondition.Serializer();
        ItemComponentsCondition parsed = serializer.fromJson(id("c"), condition, true);
        assertTrue(parsed.isInverted());
        assertSame(QuestlinesArc.ITEM_COMPONENTS, parsed.getType());

        RegistryFriendlyByteBuf buf = TestBuffers.buffer();
        serializer.toNetwork(buf, parsed);
        boolean inverted = buf.readBoolean();
        ItemComponentsCondition copy = serializer.fromNetwork(id("c"), buf, inverted);
        assertEquals(0, buf.readableBytes());
        assertTrue(copy.isInverted());
        assertEquals(descriptionArgument(parsed), descriptionArgument(copy));
    }

    @Test
    void describesTheComponentsItChecks() {
        ItemComponentsCondition condition = new ItemComponentsCondition(false,
                json("{\"components\":{\"minecraft:custom_name\":\"x\",\"minecraft:rarity\":\"epic\"}}"), ComponentMatch.NONE);
        assertEquals("minecraft:custom_name, minecraft:rarity", descriptionArgument(condition));
        assertEquals("", descriptionArgument(new ItemComponentsCondition(false, new JsonObject(), ComponentMatch.NONE)));
    }

    @Test
    void anActionWithoutAnItemDoesNotMatch() {
        ItemComponentsCondition condition = new ItemComponentsCondition(false, new JsonObject(), ComponentMatch.NONE);
        assertFalse(condition.isMet(new ActionData(null, QuestlinesArc.ON_QUEST_COMPLETE, Map.of())));
        assertFalse(condition.isMet(new ActionData(null, QuestlinesArc.ON_QUEST_COMPLETE, Map.of(IActionDataType.ITEM_STACK, ItemStack.EMPTY))));
    }

    private static Object descriptionArgument(ItemComponentsCondition condition) {
        return ((TranslatableContents) condition.getDescription().getContents()).getArgs()[0];
    }
}
