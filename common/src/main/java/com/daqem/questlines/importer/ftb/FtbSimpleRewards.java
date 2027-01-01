package com.daqem.questlines.importer.ftb;

import com.daqem.questlines.engine.Stages;
import com.daqem.questlines.importer.ImportReport;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Converts the FTB rewards that stand on their own: items, XP, commands, advancements, toasts, game stages and custom
 * rewards. Table rewards and loot crates are {@link FtbRewardTables}' job.
 */
final class FtbSimpleRewards {

    private static final Pattern UNSUPPORTED_PLACEHOLDER =
            Pattern.compile("\\{(chapter|quest|team|team_id|long_team_id|member_count|online_member_count)}");

    private final ImportReport report;
    private final FtbItems items;
    private final boolean fileTeamRewards;

    FtbSimpleRewards(FtbConversion conversion, FtbItems items) {
        this.report = conversion.report();
        this.items = items;
        this.fileTeamRewards = conversion.file().teamRewards();
    }

    /** The reward's type without the {@code ftbquests:} prefix. */
    static String rewardType(JsonObject reward) {
        String type = Nbt.str(reward, "type");
        return type.startsWith("ftbquests:") ? type.substring("ftbquests:".length()) : type;
    }

    /** Whether an FTB reward hands out loot crates, which become crate rewards of their table. */
    static boolean isCrateReward(String type, JsonObject nbt) {
        return type.equals("item") && FtbItems.isCrate(nbt.get("item"));
    }

    /** The Questlines reward, or null (reported) when the reward cannot be imported. */
    @Nullable JsonObject reward(String type, JsonObject nbt, String source, String target) {
        return switch (type) {
            case "item" -> item(nbt, source, target);
            case "xp" -> xp(Nbt.integer(nbt, "xp", 100), false);
            case "xp_levels" -> xp(Nbt.integer(nbt, "xp_levels", 1), true);
            case "command" -> command(nbt, source, target);
            case "advancement" -> advancement(nbt);
            case "toast" -> toast(nbt);
            case "gamestage" -> stage(nbt, source, target);
            case "custom" -> custom(nbt, source, target);
            default -> {
                report.unmapped(source, target, "reward " + Nbt.str(nbt, "type"), "Reward type has no Questlines counterpart");
                yield null;
            }
        };
    }

    /** Adds the reward's icon, and reports team rewards that become per-player rewards. */
    void decorate(JsonObject converted, JsonObject nbt, String source, String target) {
        JsonElement icon = items.icon(nbt, source, target);
        if (icon != null) {
            converted.add("icon", icon);
        }
        if (Nbt.bool(nbt, "team_reward") && !fileTeamRewards) {
            report.approximated(source, target, "team_reward", "Given to each player who claims it, not once per team");
        }
    }

    private @Nullable JsonObject item(JsonObject nbt, String source, String target) {
        FtbItems.ItemStack item = FtbItems.stack(nbt.get("item"));
        if (item.error() != null || item.id().startsWith("#")) {
            report.unmapped(source, target, "reward item", item.error() != null ? item.error() : "A tag is not an item");
            return null;
        }
        int count = Nbt.integer(nbt, "count", 0);
        JsonObject reward = new JsonObject();
        reward.addProperty("type", "item");
        reward.add("item", FtbItems.json(item, false));
        reward.addProperty("count", count > 0 ? count : item.count());
        if (Nbt.integer(nbt, "random_bonus", 0) > 0) {
            report.approximated(source, target, "random_bonus", "Random bonus of up to " + Nbt.integer(nbt, "random_bonus", 0) + " items dropped");
        }
        if (Nbt.bool(nbt, "only_one")) {
            report.approximated(source, target, "only_one", "Given to every claiming player, not only one");
        }
        if (item.legacyTag()) {
            report.approximated(source, target, "item", "Pre-1.20.5 item NBT dropped");
        }
        return reward;
    }

    private static JsonObject xp(int amount, boolean levels) {
        JsonObject reward = new JsonObject();
        reward.addProperty("type", "xp");
        reward.addProperty("amount", amount);
        if (levels) {
            reward.addProperty("levels", true);
        }
        return reward;
    }

    private @Nullable JsonObject command(JsonObject nbt, String source, String target) {
        String command = Nbt.str(nbt, "command").trim();
        if (command.startsWith("/")) {
            command = command.substring(1);
        }
        if (command.isEmpty()) {
            report.unmapped(source, target, "reward command", "Empty command");
            return null;
        }
        String converted = command.replace("{p}", "{player}").replace("{x}", "~").replace("{y}", "~").replace("{z}", "~");
        Matcher left = UNSUPPORTED_PLACEHOLDER.matcher(converted);
        if (left.find()) {
            report.approximated(source, target, "command", "Placeholder {" + left.group(1) + "} has no Questlines counterpart and is left as is");
        }
        JsonObject reward = new JsonObject();
        reward.addProperty("type", "command");
        reward.addProperty("command", converted);
        if (!Nbt.str(nbt, "feedback_message").isEmpty()) {
            report.unmapped(source, target, "feedback_message", "Command feedback messages are not shown");
        }
        if (!Nbt.bool(nbt, "elevate_perms") && Nbt.integer(nbt, "permission_level", 0) < 2) {
            report.info(source, target, "permission_level", "Command rewards run with server permissions");
        }
        return reward;
    }

    private static JsonObject advancement(JsonObject nbt) {
        JsonObject reward = new JsonObject();
        reward.addProperty("type", "advancement");
        reward.addProperty("advancement", Nbt.str(nbt, "advancement"));
        if (!Nbt.str(nbt, "criterion").isEmpty()) {
            reward.addProperty("criterion", Nbt.str(nbt, "criterion"));
        }
        return reward;
    }

    private static JsonObject toast(JsonObject nbt) {
        JsonObject reward = new JsonObject();
        reward.addProperty("type", "toast");
        String description = Nbt.str(nbt, "description");
        if (!description.isEmpty()) {
            reward.add("message", FtbText.text(description));
        }
        return reward;
    }

    private @Nullable JsonObject stage(JsonObject nbt, String source, String target) {
        String stage = Nbt.str(nbt, "stage");
        String lower = stage.toLowerCase(Locale.ROOT);
        if (!Stages.isValid(lower)) {
            report.unmapped(source, target, "reward gamestage", "Stage name '" + stage + "' is not a valid Questlines stage");
            return null;
        }
        if (!lower.equals(stage)) {
            report.approximated(source, target, "stage", "Stage '" + stage + "' renamed to '" + lower + "'");
        }
        JsonObject reward = new JsonObject();
        reward.addProperty("type", "stage");
        reward.addProperty("stage", lower);
        if (Nbt.bool(nbt, "remove")) {
            reward.addProperty("remove", true);
        }
        return reward;
    }

    private JsonObject custom(JsonObject nbt, String source, String target) {
        JsonObject reward = new JsonObject();
        reward.addProperty("type", "custom");
        JsonObject data = new JsonObject();
        data.addProperty("ftbquests_id", Nbt.hex(nbt.get("id")));
        reward.add("data", data);
        report.info(source, target, "reward custom", "Custom rewards need a handler (QuestlinesEvents or the API)");
        return reward;
    }
}
