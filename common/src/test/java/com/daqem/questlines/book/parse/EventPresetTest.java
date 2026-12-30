package com.daqem.questlines.book.parse;

import com.daqem.questlines.book.objective.EventPreset;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNotNull;

class EventPresetTest {

    @Test
    void allExpectedPresetsAreHandled() {
        List<String> presets = List.of(
                "break_block", "place_block", "interact_block",
                "harvest_crop", "plant_crop", "strip_log", "till_soil",
                "kill", "hurt_entity", "tame", "breed", "interact_entity", "trade",
                "craft", "smelt", "brew", "enchant", "grind", "use_anvil",
                "eat", "drink", "use_item", "throw_item", "fish", "pickup_item",
                "travel", "earn_advancement", "change_dimension", "add_effect", "jump", "die",
                "arc"
        );
        for (String preset : presets) {
            assertNotNull(ObjectiveTypes.get(preset), "Expected an objective type for " + preset);
        }
        assertNotNull(EventPreset.get("hurt_entity"));
        assertNotNull(EventPreset.get("grind"));
        assertNotNull(EventPreset.get("use_anvil"));
        assertNotNull(EventPreset.get("throw_item"));
        assertNotNull(EventPreset.get("die"));
    }
}
