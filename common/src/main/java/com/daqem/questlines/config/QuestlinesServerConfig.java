package com.daqem.questlines.config;

import com.daqem.knot.api.platform.Platform;
import com.daqem.questlines.Questlines;
import com.daqem.yamlconfig.api.config.ConfigExtension;
import com.daqem.yamlconfig.api.config.ConfigType;
import com.daqem.yamlconfig.api.config.IConfig;
import com.daqem.yamlconfig.api.config.IConfigBuilder;
import com.daqem.yamlconfig.api.config.entry.IConfigEntry;
import com.daqem.yamlconfig.impl.config.ConfigBuilder;

/**
 * Server settings stored in {@code config/questlines/questlines-server.yaml}.
 */
public final class QuestlinesServerConfig {

    public static final IConfig CONFIG;

    public static final IConfigEntry<Boolean> GIVE_BOOK_ON_FIRST_JOIN;
    public static final IConfigEntry<Boolean> KEEP_BOOK_ON_DEATH;
    public static final IConfigEntry<Boolean> EDITOR_ENABLED;
    public static final IConfigEntry<Integer> STATE_CHECK_INTERVAL;
    public static final IConfigEntry<Boolean> USE_REWARD_INBOX;
    public static final IConfigEntry<String> TEAM_PROVIDER;
    public static final IConfigEntry<Boolean> QUEST_BOARD;
    public static final IConfigEntry<Boolean> SUBMISSION_STATION;
    public static final IConfigEntry<Boolean> QUEST_DISPLAY;
    public static final IConfigEntry<Boolean> QUEST_BARRIER;
    public static final IConfigEntry<Boolean> QUEST_DETECTOR;
    public static final IConfigEntry<String> JOIN_POLICY;
    public static final IConfigEntry<String> LEAVE_POLICY;
    public static final IConfigEntry<Boolean> CRATES_ENABLED;
    public static final IConfigEntry<Boolean> CRATE_MOB_DROPS;
    public static final IConfigEntry<Boolean> COLLECT_STATS;

    static {
        IConfigBuilder builder = new ConfigBuilder(
                Questlines.MOD_ID,
                "questlines-server",
                ConfigExtension.YAML,
                ConfigType.SERVER,
                Platform.INFO.getConfigFolder().resolve(Questlines.MOD_ID)
        );

        builder.push("book");
        GIVE_BOOK_ON_FIRST_JOIN = builder.defineBoolean("give_on_first_join", false)
                .withComments("Give each player a Quest Book item the first time they join the world.");
        KEEP_BOOK_ON_DEATH = builder.defineBoolean("keep_on_death", true)
                .withComments("Keep the Quest Book item in the player's inventory when they die.");
        builder.pop();

        builder.push("editor");
        EDITOR_ENABLED = builder.defineBoolean("enabled", true)
                .withComments("Allow the in-game quest editor and playtest mode. When off, nobody can edit or playtest, not even",
                        "operators or the owner of a singleplayer world, and the Edit and Playtest buttons are hidden. Turn",
                        "this off in a modpack you ship, so players cannot change its quests.");
        builder.pop();

        builder.push("engine");
        STATE_CHECK_INTERVAL = builder.defineInteger("state_check_interval_ticks", 20, 1, 200)
                .withComments("How often (in ticks) state and condition objectives are re-evaluated per player.");
        builder.pop();

        builder.push("rewards");
        USE_REWARD_INBOX = builder.defineBoolean("use_reward_inbox", true)
                .withComments("Store overflow item rewards in the player's Reward Inbox instead of dropping them on the ground.");
        builder.pop();

        builder.push("reward_crates");
        CRATES_ENABLED = builder.defineBoolean("enabled", true)
                .withComments("Allow Reward Crates: 'crate' rewards give them and players can open them. When off, 'crate'",
                        "rewards roll their table right away instead, and crates cannot be opened.");
        CRATE_MOB_DROPS = builder.defineBoolean("mob_drops", true)
                .withComments("Let reward tables with 'crate_drops' drop their crate from mobs killed by players.");
        builder.pop();

        builder.push("teams");
        TEAM_PROVIDER = builder.defineString("provider", "auto", 1, 64)
                .withComments("Who counts as a team for quests with 'scope: team': 'party' (built-in /questlines party),",
                        "'scoreboard' (vanilla teams), 'opac' (Open Parties and Claims parties, when installed), the name of a",
                        "provider added by another mod, 'auto' (the first that knows the player) or 'none' (team quests use",
                        "each player's own progress).");
        JOIN_POLICY = builder.defineString("join_policy", "highest", 1, 32)
                .withComments("What happens to a player's team quest progress when they join a team: 'highest' (merge, the",
                        "furthest progress wins per quest, completion counts and cooldowns included), 'team' (keep the team's",
                        "progress) or 'player' (the player's progress replaces the team's where they have any).");
        LEAVE_POLICY = builder.defineString("leave_policy", "personal", 1, 32)
                .withComments("What a player keeps when they leave a team: 'personal' (their own progress from before they",
                        "joined) or 'copy' (a copy of the team's progress, including completions, cooldowns and claims).");
        builder.pop();

        builder.push("blocks");
        QUEST_BOARD = builder.defineBoolean("quest_board", true)
                .withComments("Enable the Quest Board. Disabled world blocks stay in the world with their settings but do",
                        "nothing: they cannot be placed, used or configured until they are enabled again.");
        SUBMISSION_STATION = builder.defineBoolean("submission_station", true)
                .withComments("Enable the Submission Station. When disabled it accepts nothing from hoppers or pipes and its",
                        "recipe is removed.");
        QUEST_DISPLAY = builder.defineBoolean("quest_display", true)
                .withComments("Enable the Quest Display.");
        QUEST_BARRIER = builder.defineBoolean("quest_barrier", true)
                .withComments("Enable the Quest Barrier. A disabled barrier is solid for everyone without the barrier bypass",
                        "permission, so gated areas stay closed.");
        QUEST_DETECTOR = builder.defineBoolean("quest_detector", true)
                .withComments("Enable the Quest Detector. A disabled detector emits no redstone signal and ignores pulses.");
        builder.pop();

        builder.push("stats");
        COLLECT_STATS = builder.defineBoolean("collect", true)
                .withComments("Record per-quest completion rates and unlock-to-complete play times for the editor's stats",
                        "overlay. Kept in world data and only shown to editors; never sent anywhere else.");
        builder.pop();

        CONFIG = builder.build();
    }

    private QuestlinesServerConfig() {
    }

    /**
     * Empty on purpose: the first call runs this class's static initializer, which builds the config and reads its
     * file. Called during mod initialization so the file exists before anything reads a setting.
     */
    public static void ensureLoaded() {
    }
}
