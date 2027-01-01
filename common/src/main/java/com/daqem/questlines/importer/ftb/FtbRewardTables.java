package com.daqem.questlines.importer.ftb;

import com.daqem.questlines.book.parse.BookParser;
import com.daqem.questlines.book.parse.ParseContext;
import com.daqem.questlines.importer.ImportReport;
import com.daqem.questlines.importer.ftb.FtbIndex.Table;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Converts FTB reward tables into Questlines reward table documents, and the rewards that use them: random, loot,
 * choice and all-table rewards, and items that hand out loot crates. A table is written the first time it is needed,
 * so a table always comes before the tables and quests that reference it.
 */
final class FtbRewardTables {

    private final FtbConversion conversion;
    private final ImportReport report;
    private final FtbLocalizedText text;
    private final FtbItems items;
    private final FtbSimpleRewards simple;
    private final FtbCrates crates;

    FtbRewardTables(FtbConversion conversion, FtbLocalizedText text, FtbItems items, FtbSimpleRewards simple) {
        this.conversion = conversion;
        this.report = conversion.report();
        this.text = text;
        this.items = items;
        this.simple = simple;
        this.crates = new FtbCrates(conversion, text);
    }

    /** Whether the reward type takes its rewards from a table. */
    static boolean isTableReward(String type) {
        return type.equals("choice") || type.equals("random") || type.equals("loot") || type.equals("all_table");
    }

    /** Number of reward tables written. */
    int converted() {
        return (int) conversion.index().tablesByHex.values().stream().filter(t -> t.converted).count();
    }

    // ---------------------------------------------------------------- table rewards

    /**
     * Random, loot, choice and all-table rewards, referencing an imported table or carrying an inline one. An inline
     * all-table reward gives every entry on its own: those go to {@code expanded} and the result is null.
     */
    @Nullable JsonObject tableReward(String type, JsonObject nbt, String source, String target, List<JsonObject> expanded) {
        String tableHex = Nbt.hex(nbt.get("table_id"));
        Table table = tableHex == null ? null : conversion.index().tablesByHex.get(tableHex);
        JsonObject tableNbt = table != null ? table.file.nbt() : nbt.has("table_data") ? nbt.getAsJsonObject("table_data") : null;
        if (tableNbt == null) {
            report.unmapped(source, target, "reward " + type, "References a reward table that does not exist");
            return null;
        }
        if (table != null && !table.converted) {
            write(table);
        }
        // Loot rewards roll their table once; random rewards roll it loot_size times.
        int rolls = type.equals("loot") ? 1 : Math.max(1, Nbt.integer(tableNbt, "loot_size", 1));
        String lootTable = Nbt.str(tableNbt, "loot_table_id");
        if (!lootTable.isEmpty() && Nbt.compounds(tableNbt, "rewards").isEmpty()) {
            return lootTableReward(lootTable, tableNbt);
        }
        if (type.equals("loot") && Nbt.dbl(tableNbt, "empty_weight", 0) > 0) {
            report.approximated(source, target, "empty_weight", "Rolls always give a reward: the chance of nothing is not imported");
        }
        return table != null ? referencedTableReward(type, table, rolls, source, target)
                : inlineTableReward(type, tableNbt, rolls, source, target, expanded);
    }

    /** A table that only names a vanilla loot table. */
    private static JsonObject lootTableReward(String lootTable, JsonObject tableNbt) {
        JsonObject reward = new JsonObject();
        reward.addProperty("type", "loot_table");
        reward.addProperty("loot_table", lootTable);
        int lootRolls = Math.max(1, Nbt.integer(tableNbt, "loot_size", 1));
        if (lootRolls > 1) {
            reward.addProperty("rolls", lootRolls);
        }
        return reward;
    }

    private @Nullable JsonObject referencedTableReward(String type, Table table, int rolls, String source, String target) {
        if (!table.converted) {
            report.unmapped(source, target, "reward " + type, "Its reward table " + table.hex + " could not be imported");
            return null;
        }
        JsonObject reward = new JsonObject();
        if (type.equals("loot") && table.file.nbt().has("loot_crate")) {
            // The loot reward of a crate table hands out the crate: one roll the player opens later.
            reward.addProperty("type", "crate");
            reward.addProperty("table", table.id);
            return reward;
        }
        switch (type) {
            case "choice" -> reward.addProperty("type", "choice");
            case "all_table" -> reward.addProperty("type", "table");
            default -> {
                reward.addProperty("type", "random");
                if (rolls > 1) {
                    reward.addProperty("rolls", rolls);
                }
            }
        }
        reward.addProperty("table", table.id);
        return reward;
    }

    private @Nullable JsonObject inlineTableReward(String type, JsonObject tableNbt, int rolls, String source, String target,
                                                   List<JsonObject> expanded) {
        List<JsonObject> entries = entries(tableNbt, target);
        if (entries.isEmpty()) {
            report.unmapped(source, target, "reward " + type, "Its inline reward table has no importable rewards");
            return null;
        }
        if (type.equals("all_table")) {
            for (JsonObject entry : entries) {
                entry.remove("weight");
                expanded.add(entry);
            }
            return null;
        }
        JsonArray array = new JsonArray();
        entries.forEach(entry -> {
            if (type.equals("choice")) {
                entry.remove("weight");
            }
            array.add(entry);
        });
        JsonObject reward = new JsonObject();
        reward.addProperty("type", type.equals("choice") ? "choice" : "random");
        if (!type.equals("choice") && rolls > 1) {
            reward.addProperty("rolls", rolls);
        }
        reward.add("rewards", array);
        return reward;
    }

    /** An item reward that gives loot crates: a crate reward of the crate's table. */
    @Nullable JsonObject crateReward(JsonObject nbt, String source, String target) {
        String crateId = FtbItems.crateId(nbt.get("item"));
        Table table = conversion.index().cratesById.get(crateId);
        if (table == null) {
            String hex = Nbt.hex(crateId);
            table = hex == null ? null : conversion.index().cratesById.get(hex);
        }
        if (table == null) {
            report.unmapped(source, target, "reward loot crate", "No reward table has the loot crate '" + crateId + "'");
            return null;
        }
        if (table.writing) {
            report.unmapped(source, target, "reward loot crate", "The crate of reward table " + table.hex
                    + " would contain itself, directly or through other crates");
            return null;
        }
        write(table);
        if (!table.converted) {
            report.unmapped(source, target, "reward loot crate", "Its reward table " + table.hex + " could not be imported");
            return null;
        }
        int count = Nbt.integer(nbt, "count", 0);
        if (count <= 0 && nbt.get("item").isJsonObject()) {
            JsonObject item = nbt.getAsJsonObject("item");
            count = Nbt.integer(item, item.has("count") ? "count" : "Count", 1);
        }
        JsonObject reward = new JsonObject();
        reward.addProperty("type", "crate");
        reward.addProperty("table", table.id);
        if (count > 1) {
            reward.addProperty("count", count);
        }
        return reward;
    }

    // ---------------------------------------------------------------- table documents

    /** The importable rewards of a table, with their weights. */
    private List<JsonObject> entries(JsonObject tableNbt, String target) {
        List<JsonObject> entries = new ArrayList<>();
        for (JsonObject rewardNbt : Nbt.compounds(tableNbt, "rewards")) {
            JsonObject entry = entry(rewardNbt, target);
            if (entry != null) {
                entries.add(entry);
            }
        }
        return entries;
    }

    private @Nullable JsonObject entry(JsonObject rewardNbt, String target) {
        String rewardHex = Nbt.hex(rewardNbt.get("id"));
        String source = "reward " + (rewardHex == null ? "?" : rewardHex);
        String type = FtbSimpleRewards.rewardType(rewardNbt);
        if (isTableReward(type)) {
            report.unmapped(source, target, "reward " + type, "Reward tables cannot contain table rewards");
            return null;
        }
        boolean crate = FtbSimpleRewards.isCrateReward(type, rewardNbt);
        // A crate of another table: that table is written first, and the book loads tables in reference order.
        JsonObject converted = crate ? crateReward(rewardNbt, source, target) : simple.reward(type, rewardNbt, source, target);
        if (converted == null) {
            return null;
        }
        simple.decorate(converted, rewardNbt, source, target);
        // Crates reference an imported table, which the one-quest check book does not have.
        String error = crate ? null : conversion.validator().reward(converted);
        if (error != null) {
            report.unmapped(source, target, "reward " + Nbt.str(rewardNbt, "type"), error);
            return null;
        }
        double weight = Nbt.dbl(rewardNbt, "weight", 1);
        if (weight <= 0) {
            report.approximated(source, target, "weight", "Weight 0 (always given) became weight 1");
            weight = 1;
        }
        if (weight != 1) {
            converted.add("weight", FtbLayout.number(weight));
        }
        return converted;
    }

    /** Writes a table's document unless it is written already or being written. */
    void write(Table table) {
        if (table.converted || table.writing) {
            return;
        }
        table.writing = true;
        try {
            writeContent(table);
        } finally {
            table.writing = false;
        }
    }

    private void writeContent(Table table) {
        JsonObject nbt = table.file.nbt();
        Identifier id = conversion.id(table.id);
        String target = conversion.ns() + ":" + BookParser.REWARD_TABLES_PREFIX + table.id;
        String source = "reward_table " + table.hex;
        List<JsonObject> entries = entries(nbt, target);
        if (entries.isEmpty()) {
            if (Nbt.str(nbt, "loot_table_id").isEmpty()) {
                report.unmapped(source, target, "reward table", "Has no importable rewards");
            }
            return;
        }
        JsonObject json = new JsonObject();
        JsonElement title = text.single(new FtbLocalizedText.Owner("reward_table", table.hex, nbt), "title", "title", target,
                ParseContext.langKey("reward_table", id, "title"));
        if (title != null) {
            json.add("title", title);
        }
        JsonElement icon = items.icon(nbt, source, target);
        if (icon != null) {
            json.add("icon", icon);
        }
        if (Nbt.bool(nbt, "hide_tooltip")) {
            json.addProperty("hide_preview", true);
        }
        JsonArray rewards = new JsonArray();
        entries.forEach(rewards::add);
        json.add("rewards", rewards);
        crates.addTo(json, nbt, source, target);
        conversion.documents().put(conversion.id(BookParser.REWARD_TABLES_PREFIX + table.id), json);
        table.converted = true;
    }
}
