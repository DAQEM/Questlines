package com.daqem.questlines.book.objective;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Friendly objective types that expand to an Arc action plus a target condition.
 *
 * @param name       preset name used as the objective {@code type}
 * @param arcAction  the Arc action type id
 * @param target     what the preset targets
 * @param countMode  default count mode
 */
public record EventPreset(String name, String arcAction, EventTarget target, CountMode countMode) {

    private static final Map<String, EventPreset> PRESETS = new LinkedHashMap<>();

    static {
        register("break_block", "arc:on_break_block", EventTarget.BLOCK, CountMode.OCCURRENCES);
        register("place_block", "arc:on_place_block", EventTarget.BLOCK, CountMode.OCCURRENCES);
        register("interact_block", "arc:on_interact_block", EventTarget.BLOCK, CountMode.OCCURRENCES);
        register("harvest_crop", "arc:on_harvest_crop", EventTarget.BLOCK, CountMode.OCCURRENCES);
        register("plant_crop", "arc:on_plant_crop", EventTarget.BLOCK, CountMode.OCCURRENCES);
        register("strip_log", "arc:on_strip_log", EventTarget.BLOCK, CountMode.OCCURRENCES);
        register("till_soil", "arc:on_till_soil", EventTarget.BLOCK, CountMode.OCCURRENCES);
        register("kill", "arc:on_kill_entity", EventTarget.ENTITY, CountMode.OCCURRENCES);
        register("hurt_entity", "arc:on_hurt_entity", EventTarget.ENTITY, CountMode.OCCURRENCES);
        register("tame", "arc:on_tame_animal", EventTarget.ENTITY, CountMode.OCCURRENCES);
        register("breed", "arc:on_breed_animal", EventTarget.ENTITY, CountMode.OCCURRENCES);
        register("interact_entity", "arc:on_interact_entity", EventTarget.ENTITY, CountMode.OCCURRENCES);
        register("craft", "arc:on_craft_item", EventTarget.ITEM, CountMode.ITEM_COUNT);
        register("smelt", "arc:on_smelt_item", EventTarget.ITEM, CountMode.ITEM_COUNT);
        register("fish", "arc:on_fished_up_item", EventTarget.ITEM, CountMode.ITEM_COUNT);
        register("pickup_item", "arc:on_pickup_item", EventTarget.ITEM, CountMode.ITEM_COUNT);
        register("eat", "arc:on_eat", EventTarget.ITEM, CountMode.OCCURRENCES);
        register("drink", "arc:on_drink", EventTarget.ITEM, CountMode.OCCURRENCES);
        register("use_item", "arc:on_use_item", EventTarget.ITEM, CountMode.OCCURRENCES);
        register("throw_item", "arc:on_throw_item", EventTarget.ITEM, CountMode.OCCURRENCES);
        register("enchant", "arc:on_enchant_item", EventTarget.ITEM, CountMode.OCCURRENCES);
        register("grind", "arc:on_grind_item", EventTarget.ITEM, CountMode.OCCURRENCES);
        register("use_anvil", "arc:on_use_anvil", EventTarget.ITEM, CountMode.OCCURRENCES);
        register("brew", "arc:on_brew_potion", EventTarget.NONE, CountMode.OCCURRENCES);
        register("trade", "arc:on_trade_with_villager", EventTarget.NONE, CountMode.OCCURRENCES);
        register("jump", "arc:on_jump", EventTarget.NONE, CountMode.OCCURRENCES);
        register("die", "arc:on_death", EventTarget.NONE, CountMode.OCCURRENCES);
    }

    private static void register(String name, String arcAction, EventTarget target, CountMode countMode) {
        PRESETS.put(name, new EventPreset(name, arcAction, target, countMode));
    }

    public static EventPreset get(String name) {
        return PRESETS.get(name);
    }

    public static Map<String, EventPreset> all() {
        return PRESETS;
    }
}
