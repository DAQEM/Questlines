package com.daqem.questlines.importer.ftb;

import com.google.gson.JsonObject;

/** The file level settings of {@code data.snbt} that chapters and quests inherit. */
record FtbFileDefaults(String shape, boolean flexible, String autoclaim, boolean consumeItems, boolean teamRewards) {

    static FtbFileDefaults of(JsonObject data) {
        String autoclaim = Nbt.str(data, "default_autoclaim_rewards");
        return new FtbFileDefaults(Nbt.str(data, "default_quest_shape"),
                Nbt.str(data, "progression_mode").equals("flexible"),
                autoclaim.isEmpty() || autoclaim.equals("default") ? "disabled" : autoclaim,
                Nbt.bool(data, "default_consume_items"),
                Nbt.bool(data, "default_reward_team"));
    }
}
