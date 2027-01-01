package com.daqem.questlines.importer.ftb;

import com.daqem.questlines.book.parse.BookParser;
import com.daqem.questlines.importer.ImportReport;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Converts the rewards of an FTB quest, with their titles and translations, and how the quest's rewards are claimed.
 */
final class FtbRewardConverter {

    private final FtbConversion conversion;
    private final ImportReport report;
    private final FtbLocalizedText text;
    private final FtbSimpleRewards simple;
    private final FtbRewardTables tables;
    private final String fileAutoclaim;
    /** Converted quest rewards whose title came from an FTB reward, by identity, to the reward's hex id. */
    private final Map<JsonObject, String> titledRewards = new IdentityHashMap<>();

    FtbRewardConverter(FtbConversion conversion, FtbLocalizedText text, FtbSimpleRewards simple, FtbRewardTables tables) {
        this.conversion = conversion;
        this.report = conversion.report();
        this.text = text;
        this.simple = simple;
        this.tables = tables;
        this.fileAutoclaim = conversion.file().autoclaim();
    }

    /** The Questlines claim mode of an FTB autoclaim setting. */
    static String claimFor(String autoclaim) {
        return switch (autoclaim) {
            case "enabled" -> "auto";
            case "no_toast", "invisible" -> "auto_silent";
            default -> "manual";
        };
    }

    /** Adds the quest's {@code rewards} and, when it differs from the book's, its {@code claim} mode. */
    void addTo(JsonObject quest, JsonObject questNbt, Identifier questId, String source) {
        String target = questId.toString();
        JsonArray rewards = new JsonArray();
        List<String> autoclaims = new ArrayList<>();
        for (JsonObject reward : Nbt.compounds(questNbt, "rewards")) {
            String rewardHex = Nbt.hex(reward.get("id"));
            String auto = Nbt.str(reward, "auto");
            autoclaims.add(auto.isEmpty() || auto.equals("default") ? fileAutoclaim : auto);
            if (rewardHex != null) {
                conversion.ids().rewards.put(rewardHex, target);
            }
            for (JsonObject converted : reward(reward, rewardHex, target)) {
                String titleHex = titledRewards.remove(converted);
                if (titleHex != null) {
                    // Every locale's title goes under the reward's derived key, now that its index is known.
                    text.translations(new FtbLocalizedText.Owner("reward", titleHex, reward), "title",
                            BookParser.rewardKey(questId, rewards.size()) + ".title");
                }
                rewards.add(converted);
                report.count("rewards", 1);
            }
        }
        if (!rewards.isEmpty()) {
            quest.add("rewards", rewards);
        }
        if (!autoclaims.isEmpty()) {
            claim(quest, autoclaims, source, target);
        }
    }

    /** One claim mode for all rewards: Questlines claims a quest's rewards together. */
    private void claim(JsonObject quest, List<String> autoclaims, String source, String target) {
        String first = claimFor(autoclaims.getFirst());
        boolean mixed = autoclaims.stream().map(FtbRewardConverter::claimFor).anyMatch(claim -> !claim.equals(first));
        String claim = mixed ? "manual" : first;
        if (mixed) {
            report.approximated(source, target, "auto", "Rewards mix automatic and manual claiming; all are claimed manually");
        }
        if (!claim.equals(claimFor(fileAutoclaim))) {
            quest.addProperty("claim", claim);
        }
    }

    /** Converts a quest reward; usually one Questlines reward, several for an inline "all of table" reward. */
    private List<JsonObject> reward(JsonObject nbt, @Nullable String hex, String target) {
        String source = "reward " + (hex == null ? "?" : hex);
        String type = FtbSimpleRewards.rewardType(nbt);
        List<JsonObject> result = new ArrayList<>();
        if (FtbRewardTables.isTableReward(type)) {
            JsonObject converted = tables.tableReward(type, nbt, source, target, result);
            if (converted != null) {
                decorate(converted, nbt, hex, source, target);
                result.add(converted);
            }
            return result;
        }
        JsonObject converted = FtbSimpleRewards.isCrateReward(type, nbt) ? tables.crateReward(nbt, source, target)
                : simple.reward(type, nbt, source, target);
        if (converted == null) {
            return result;
        }
        decorate(converted, nbt, hex, source, target);
        // Crates reference an imported table, which the one-quest check book does not have.
        String error = converted.get("type").getAsString().equals("crate") ? null : conversion.validator().reward(converted);
        if (error != null) {
            report.unmapped(source, target, "reward " + Nbt.str(nbt, "type"), error);
            return result;
        }
        result.add(converted);
        return result;
    }

    private void decorate(JsonObject converted, JsonObject nbt, @Nullable String hex, String source, String target) {
        if (hex != null) {
            // The derived lang key needs the reward's index in the quest, so the quest records the translations.
            JsonElement title = text.single(new FtbLocalizedText.Owner("reward", hex, nbt), "title", "title", target, null);
            if (title != null) {
                converted.add("title", title);
                titledRewards.put(converted, hex);
            }
        }
        simple.decorate(converted, nbt, source, target);
    }
}
