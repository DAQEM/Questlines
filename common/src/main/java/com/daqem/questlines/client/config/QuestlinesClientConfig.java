package com.daqem.questlines.client.config;

import com.daqem.knot.api.platform.Platform;
import com.daqem.questlines.Questlines;
import com.daqem.questlines.client.BookKeys;
import com.daqem.yamlconfig.api.config.ConfigExtension;
import com.daqem.yamlconfig.api.config.ConfigType;
import com.daqem.yamlconfig.api.config.IConfig;
import com.daqem.yamlconfig.api.config.IConfigBuilder;
import com.daqem.yamlconfig.api.config.entry.IConfigEntry;
import com.daqem.yamlconfig.impl.config.ConfigBuilder;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Client settings, editable in YamlConfig's config screen. Values are read every time they are used, so changes
 * apply as soon as the screen is saved.
 */
public final class QuestlinesClientConfig {

    public static final IConfig CONFIG;

    public static final IConfigEntry<Boolean> HUD_ENABLED;
    public static final IConfigEntry<HudAnchor> HUD_ANCHOR;
    public static final IConfigEntry<Integer> HUD_X_OFFSET;
    public static final IConfigEntry<Integer> HUD_Y_OFFSET;
    public static final IConfigEntry<Double> HUD_SCALE;
    public static final IConfigEntry<Double> HUD_BACKGROUND_OPACITY;
    public static final IConfigEntry<Integer> HUD_MAX_QUESTS;
    public static final IConfigEntry<Boolean> HUD_SHOW_OBJECTIVES;
    public static final IConfigEntry<Boolean> HUD_SHOW_CLAIMABLE;
    public static final IConfigEntry<Boolean> HUD_AUTO_TRACK;

    public static final IConfigEntry<Boolean> COMPLETED_TOAST;
    public static final IConfigEntry<Boolean> UNLOCKED_TOAST;
    public static final IConfigEntry<Boolean> CLAIM_SOUND;
    public static final IConfigEntry<Boolean> PROGRESS_ACTIONBAR;
    public static final IConfigEntry<Boolean> COMPLETED_CHAT;
    public static final IConfigEntry<Boolean> QUESTLINE_COMPLETE_CARD;

    public static final IConfigEntry<Boolean> PAUSE_MENU_BUTTON;

    public static final IConfigEntry<Boolean> BOOK_SHOW_MINIMAP;
    public static final IConfigEntry<String> THEME;

    public static final IConfigEntry<Double> TEXT_SCALE;

    public static final IConfigEntry<Boolean> RECIPE_VIEWER_REWARDS;

    /** Modifier per quest book and editor shortcut, by {@link BookKeys.Default#name()}. */
    public static final Map<String, IConfigEntry<BookKeys.Modifier>> KEY_MODIFIERS;

    static {
        IConfigBuilder builder = new ConfigBuilder(
                Questlines.MOD_ID,
                "questlines-client",
                ConfigExtension.YAML,
                ConfigType.CLIENT,
                Platform.INFO.getConfigFolder().resolve(Questlines.MOD_ID)
        );

        builder.push("hud");
        HUD_ENABLED = builder.defineBoolean("enabled", true)
                .withComments("Show the pinned quests tracker.");
        HUD_ANCHOR = builder.defineEnum("anchor", HudAnchor.TOP_RIGHT, HudAnchor.class)
                .withComments("Screen anchor the tracker is attached to. Options: TOP_LEFT, TOP_CENTER, TOP_RIGHT, CENTER_LEFT, CENTER, CENTER_RIGHT, BOTTOM_LEFT, BOTTOM_CENTER, BOTTOM_RIGHT");
        HUD_X_OFFSET = builder.defineInteger("x_offset", 4, -2000, 2000)
                .withComments("Horizontal distance from the anchor corner, in GUI pixels.");
        HUD_Y_OFFSET = builder.defineInteger("y_offset", 4, -2000, 2000)
                .withComments("Vertical distance from the anchor corner, in GUI pixels.");
        HUD_SCALE = builder.defineDouble("scale", 1.0, 0.25, 4.0)
                .withComments("Size of the tracker.");
        HUD_BACKGROUND_OPACITY = builder.defineDouble("background_opacity", 0.56, 0.0, 1.0)
                .withComments("Opacity of the tracker background, from 0 (invisible) to 1 (solid).");
        HUD_MAX_QUESTS = builder.defineInteger("max_quests", 4, 1, 20)
                .withComments("Maximum number of pinned quests shown at once.");
        HUD_SHOW_OBJECTIVES = builder.defineBoolean("show_objectives", true)
                .withComments("List the objectives of each pinned quest under its title.");
        HUD_SHOW_CLAIMABLE = builder.defineBoolean("show_claimable", true)
                .withComments("Keep showing pinned quests that are completed but not yet claimed.");
        HUD_AUTO_TRACK = builder.defineBoolean("auto_track", true)
                .withComments("Automatically track recently progressed quests when space is available on the HUD.");
        builder.pop();

        builder.push("notifications");
        COMPLETED_TOAST = builder.defineBoolean("completed_toast", true)
                .withComments("Show a toast when you complete a quest.");
        UNLOCKED_TOAST = builder.defineBoolean("unlocked_toast", true)
                .withComments("Show a toast when a new quest unlocks.");
        CLAIM_SOUND = builder.defineBoolean("claim_sound", true)
                .withComments("Play a sound when you claim quest rewards.");
        PROGRESS_ACTIONBAR = builder.defineBoolean("progress_actionbar", true)
                .withComments("Show objective progress updates above the hotbar.");
        COMPLETED_CHAT = builder.defineBoolean("completed_chat", false)
                .withComments("Also post a line in chat when you complete a quest or questline. Click it to open the quest.");
        QUESTLINE_COMPLETE_CARD = builder.defineBoolean("questline_complete_card", true)
                .withComments("Show a large card in the middle of the screen when you complete every quest of a questline.");
        builder.pop();

        builder.push("pause_menu");
        PAUSE_MENU_BUTTON = builder.defineBoolean("quests_button", true)
                .withComments("Add a Quests button to the pause menu.");
        builder.pop();

        builder.push("book");
        BOOK_SHOW_MINIMAP = builder.defineBoolean("show_minimap", true)
                .withComments("Show a minimap in the corner of the quest map when the questline does not fit on screen. Toggle it in the book with M.");
        THEME = builder.defineString("theme", "")
                .withComments("Quest book theme, for example questlines:dark. Leave empty to use the theme the modpack chose.",
                        "Built in: questlines:parchment, questlines:dark, questlines:vanilla, questlines:high_contrast. The book's Theme button lists the themes the pack allows.");
        builder.pop();

        builder.push("accessibility");
        TEXT_SCALE = builder.defineDouble("text_scale", 1.0, 0.5, 2.0)
                .withComments("Size of the quest text in the detail panel, the list view and the pinned quests HUD, independent of the GUI scale.");
        builder.pop();

        builder.push("recipe_viewer");
        RECIPE_VIEWER_REWARDS = builder.defineBoolean("quest_rewards_category", true)
                .withComments("With JEI or REI installed, list which quests reward an item in a \"Quest rewards\" category. Takes effect when the viewer reloads its recipes.");
        builder.pop();

        builder.push("keys");
        Map<String, IConfigEntry<BookKeys.Modifier>> modifiers = new LinkedHashMap<>();
        for (BookKeys.Default key : BookKeys.DEFAULTS) {
            modifiers.put(key.name(), builder.defineEnum(key.name() + "_modifier", key.modifier(), BookKeys.Modifier.class)
                    .withComments("Modifier held with the \"" + key.name().replace('_', ' ') + "\" shortcut. Options: NONE, ALT, CTRL, SHIFT.",
                            "The key itself is set in Options > Controls > Key Binds > Questlines."));
        }
        KEY_MODIFIERS = Collections.unmodifiableMap(modifiers);
        builder.pop();

        CONFIG = builder.build();
    }

    private QuestlinesClientConfig() {
    }

    /**
     * Empty on purpose: the first call runs this class's static initializer, which builds the config and reads its
     * file. Called from the client entrypoint so the file exists before anything reads a setting.
     */
    public static void ensureLoaded() {
    }
}
