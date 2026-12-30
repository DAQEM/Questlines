package com.daqem.questlines.importer.ftb;

import com.google.gson.JsonObject;

/** Chapter level values that quests inherit, as Questlines questline defaults. */
record FtbChapterDefaults(String shape, double size, String visible, boolean hideDetails, boolean sequential,
                          boolean flexible, boolean repeatable, boolean consume) {

    /** The defaults of a chapter, falling back to the file's where the chapter leaves them to it. */
    static FtbChapterDefaults of(FtbIndex.Chapter chapter, FtbConversion conversion) {
        JsonObject nbt = chapter.nbt();
        FtbFileDefaults file = conversion.file();
        String shape = Nbt.str(nbt, "default_quest_shape");
        if (shape.isEmpty() || shape.equals("default")) {
            shape = file.shape();
        }
        String visible = Nbt.bool(nbt, "always_invisible") ? "never"
                : Nbt.bool(nbt, "hide_quest_until_deps_complete") ? "unlocked"
                : Nbt.bool(nbt, "hide_quest_until_deps_visible") ? "requirements_visible" : "always";
        String progression = Nbt.str(nbt, "progression_mode");
        boolean flexible = progression.isEmpty() || progression.equals("default") ? file.flexible() : progression.equals("flexible");
        Boolean consume = Nbt.tristate(nbt, "consume_items");
        return new FtbChapterDefaults(
                FtbLayout.shape(shape, conversion.report(), "chapter " + chapter.hex, conversion.ns() + ":" + chapter.line),
                Nbt.dbl(nbt, "default_quest_size", 1.0) <= 0 ? 1.0 : Nbt.dbl(nbt, "default_quest_size", 1.0),
                visible, Nbt.bool(nbt, "hide_quest_details_until_startable"), Nbt.bool(nbt, "require_sequential_tasks"),
                flexible, Nbt.bool(nbt, "default_repeatable_quest"), consume != null ? consume : file.consumeItems());
    }
}
