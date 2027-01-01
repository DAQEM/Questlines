package com.daqem.questlines.book.parse;

import com.daqem.questlines.book.objective.EventTarget;
import com.daqem.questlines.book.objective.Objective;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PresetTargetsTest {

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    @Test
    void readJoinsTheSingleAndListFields() {
        assertEquals(List.of("minecraft:stone", "minecraft:dirt", "#minecraft:logs"),
                PresetTargets.read(json("{ \"block\": \"minecraft:stone\", \"blocks\": [\"minecraft:dirt\", \"#minecraft:logs\"] }"), EventTarget.BLOCK));
        assertEquals(List.of("minecraft:zombie"), PresetTargets.read(json("{ \"entity\": \"minecraft:zombie\" }"), EventTarget.ENTITY));
        assertEquals(List.of("minecraft:apple"), PresetTargets.read(json("{ \"items\": [\"minecraft:apple\"] }"), EventTarget.ITEM));
        assertTrue(PresetTargets.read(json("{ \"block\": \"minecraft:stone\" }"), EventTarget.NONE).isEmpty());
        assertTrue(PresetTargets.read(json("{ }"), EventTarget.BLOCK).isEmpty());
    }

    @Test
    void readRejectsUnknownIdsButNotUnknownTags() {
        JsonParseException error = assertThrows(JsonParseException.class,
                () -> PresetTargets.read(json("{ \"block\": \"minecraft:not_a_block\" }"), EventTarget.BLOCK));
        assertEquals("Unknown block 'minecraft:not_a_block'", error.getMessage());
        assertThrows(JsonParseException.class, () -> PresetTargets.read(json("{ \"entities\": [\"minecraft:dragon\"] }"), EventTarget.ENTITY));
        assertEquals(List.of("#mod:anything"), PresetTargets.read(json("{ \"item\": \"#mod:anything\" }"), EventTarget.ITEM));
        assertThrows(RuntimeException.class, () -> PresetTargets.read(json("{ \"item\": \"#Bad Tag\" }"), EventTarget.ITEM));
    }

    @Test
    void oneTargetIsNamedAfterItself() {
        assertEquals("block.minecraft.stone", key(PresetTargets.names(EventTarget.BLOCK, List.of("minecraft:stone"))));
        assertEquals("entity.minecraft.zombie", key(PresetTargets.names(EventTarget.ENTITY, List.of("minecraft:zombie"))));
        assertEquals("item.minecraft.apple", key(PresetTargets.names(EventTarget.ITEM, List.of("minecraft:apple"))));
        assertEquals("tag.block.minecraft.logs", key(PresetTargets.names(EventTarget.BLOCK, List.of("#minecraft:logs"))));
        assertEquals("tag.entity_type.minecraft.raiders", key(PresetTargets.names(EventTarget.ENTITY, List.of("#minecraft:raiders"))));
        assertEquals("anything", PresetTargets.names(EventTarget.NONE, List.of("anything")).getString());
    }

    private static String key(Component component) {
        return assertInstanceOf(TranslatableContents.class, component.getContents()).getKey();
    }

    @Test
    void singleIcons() {
        assertSame(Items.STONE, PresetTargets.icon(EventTarget.BLOCK, "minecraft:stone").item().value());
        assertNull(PresetTargets.icon(EventTarget.BLOCK, "minecraft:fire"), "blocks without an item have no icon");
        assertNull(PresetTargets.icon(EventTarget.ENTITY, "#minecraft:raiders"));
        assertSame(Items.APPLE, PresetTargets.icon(EventTarget.ITEM, "minecraft:apple").item().value());
        assertNull(PresetTargets.icon(EventTarget.NONE, "minecraft:apple"));
    }

    @Test
    void iconsListEveryTargetButOnlyWhenThereAreSeveral() {
        assertEquals(List.of(), PresetTargets.icons(EventTarget.BLOCK, List.of("minecraft:stone")));
        // Spawn egg icons need data components bound by a running server, so mobs are left to in-game tests.
        List<ItemStackTemplate> two = PresetTargets.icons(EventTarget.BLOCK, List.of("minecraft:stone", "minecraft:dirt", "minecraft:fire"));
        assertEquals(List.of(Items.STONE, Items.DIRT), two.stream().map(icon -> icon.item().value()).toList());
        assertEquals(List.of(), PresetTargets.icons(EventTarget.BLOCK, List.of("minecraft:stone", "minecraft:stone")), "duplicates count once");
        assertEquals(List.of(), PresetTargets.icons(EventTarget.BLOCK, List.of("#minecraft:logs")), "tags are unbound without a server");
    }

    @Test
    void iconsAreCappedAtTheObjectiveMaximum() {
        List<String> items = BuiltInRegistries.ITEM.keySet().stream()
                .filter(id -> !id.getPath().equals("air")).limit(Objective.MAX_ICONS + 5).map(Object::toString).toList();
        assertEquals(Objective.MAX_ICONS, PresetTargets.icons(EventTarget.ITEM, items).size());
    }
}
