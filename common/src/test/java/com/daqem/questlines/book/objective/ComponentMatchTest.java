package com.daqem.questlines.book.objective;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.component.CustomData;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ComponentMatchTest {

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    @Test
    void containsMatchesObjectsListsAndNumbersPartially() {
        assertTrue(ComponentMatch.contains(JsonParser.parseString("{\"a\":1}"), JsonParser.parseString("{\"a\":1.0,\"b\":2}")));
        assertFalse(ComponentMatch.contains(JsonParser.parseString("{\"a\":1,\"c\":3}"), JsonParser.parseString("{\"a\":1,\"b\":2}")));
        assertTrue(ComponentMatch.contains(JsonParser.parseString("{\"enchantments\":{\"minecraft:sharpness\":3}}"),
                JsonParser.parseString("{\"enchantments\":{\"minecraft:sharpness\":3,\"minecraft:unbreaking\":1}}")));
        assertFalse(ComponentMatch.contains(JsonParser.parseString("{\"minecraft:sharpness\":3}"),
                JsonParser.parseString("{\"minecraft:sharpness\":2}")));
        assertTrue(ComponentMatch.contains(JsonParser.parseString("[\"b\"]"), JsonParser.parseString("[\"a\",\"b\"]")));
        assertFalse(ComponentMatch.contains(JsonParser.parseString("[\"c\"]"), JsonParser.parseString("[\"a\",\"b\"]")));
        assertTrue(ComponentMatch.contains(JsonParser.parseString("true"), JsonParser.parseString("1")));
        assertFalse(ComponentMatch.contains(JsonParser.parseString("\"x\""), JsonParser.parseString("{\"text\":\"x\"}")));
    }

    @Test
    void noComponentsIsNone() {
        assertSame(ComponentMatch.NONE, ComponentMatch.parse(JsonOps.INSTANCE, json("{\"item\":\"minecraft:stone\"}")));
    }

    @Test
    void rejectsUnknownComponents() {
        assertThrows(JsonParseException.class, () -> ComponentMatch.parse(JsonOps.INSTANCE,
                json("{\"components\":{\"minecraft:not_a_component\":1}}")));
        assertThrows(JsonParseException.class, () -> ComponentMatch.parse(JsonOps.INSTANCE,
                json("{\"components\":[1]}")));
    }

    @Test
    void customNameMatchesExactlyAndNamesTheItem() {
        ComponentMatch match = ComponentMatch.parse(JsonOps.INSTANCE, json("{\"components\":{\"custom_name\":\"Excalibur\"}}"));
        assertEquals("Excalibur", match.customName().getString());
        assertTrue(match.test(DataComponentMap.builder().set(DataComponents.CUSTOM_NAME, Component.literal("Excalibur")).build()));
        assertFalse(match.test(DataComponentMap.builder().set(DataComponents.CUSTOM_NAME, Component.literal("Stick")).build()));
        assertFalse(match.test(DataComponentMap.EMPTY));
        assertFalse(match.iconPatch().isEmpty());
    }

    @Test
    void customDataMatchesListedKeysOnly() {
        ComponentMatch match = ComponentMatch.parse(JsonOps.INSTANCE, json("{\"components\":{\"minecraft:custom_data\":{\"tier\":2}}}"));
        CompoundTag tag = new CompoundTag();
        tag.putInt("tier", 2);
        tag.putString("kind", "relic");
        assertTrue(match.test(DataComponentMap.builder().set(DataComponents.CUSTOM_DATA, CustomData.of(tag)).build()));
        CompoundTag other = new CompoundTag();
        other.putInt("tier", 1);
        assertFalse(match.test(DataComponentMap.builder().set(DataComponents.CUSTOM_DATA, CustomData.of(other)).build()));
    }
}
