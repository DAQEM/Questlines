package com.daqem.questlines.client.gui.editor;

import com.daqem.questlines.book.QuestShape;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.network.view.RequirementView;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Canvas nodes of draft quests, which keep showing while their values are being typed. */
class DraftPreviewTest {

    private static final Identifier ID = Identifier.fromNamespaceAndPath("pack", "line/iron_age");
    private static final RegistryAccess REGISTRIES = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    @Test
    void validValuesAreShown() {
        QuestView view = DraftPreview.view(REGISTRIES.createSerializationContext(JsonOps.INSTANCE), ID, json("""
                {"title": "Iron", "icon": "minecraft:stone", "size": 2, "shape": "square", "position": [3, 4],
                 "requires": ["stone_age", "Bad Id!"]}
                """));
        assertEquals("Iron", view.title().getString());
        assertTrue(view.icon().isPresent());
        assertEquals(2, view.size());
        assertEquals(QuestShape.SQUARE, view.shape());
        assertEquals(3, view.x());
        assertEquals(List.of(Identifier.fromNamespaceAndPath("pack", "line/stone_age")),
                view.requires().stream().map(RequirementView::target).toList());
    }

    @Test
    void eachInvalidValueKeepsItsOwnDefault() {
        QuestView view = DraftPreview.view(REGISTRIES.createSerializationContext(JsonOps.INSTANCE), ID, json("""
                {"title": {"text": "Iron", "color": "not_a_color"}, "icon": "mod:missing", "size": "big", "shape": "blob"}
                """));
        assertEquals("Iron Age", view.title().getString());
        assertTrue(view.icon().isEmpty());
        assertEquals(1, view.size());
        assertEquals(QuestShape.CIRCLE, view.shape());

        QuestView titled = DraftPreview.view(REGISTRIES.createSerializationContext(JsonOps.INSTANCE), ID,
                json("{\"title\": \"Iron\", \"shape\": [1]}"));
        assertEquals("Iron", titled.title().getString(), "an invalid shape no longer hides a valid title");
    }

    @Test
    void sizesAreClamped() {
        assertEquals(4, DraftPreview.view(null, ID, json("{\"size\": 10}")).size());
        assertEquals(0.25F, DraftPreview.view(null, ID, json("{\"size\": 0}")).size());
    }
}
