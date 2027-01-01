package com.daqem.questlines.importer.ftb;

import com.daqem.questlines.book.parse.BookParser;
import com.daqem.questlines.book.parse.ParseContext;
import com.daqem.questlines.importer.ImportIdMap;
import com.daqem.questlines.importer.ImportOptions;
import com.daqem.questlines.importer.ImportReport;
import com.daqem.questlines.importer.ImportResult;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.Identifier;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

/**
 * Converts a loaded {@link FtbPack} into Questlines documents. Chapter groups become categories, chapters questlines,
 * quests quests, tasks objectives, rewards rewards and reward tables reward tables. Ids are generated from file names
 * and titles; everything that has no counterpart goes to the report with its FTB id.
 */
final class FtbBookConverter {

    private final FtbConversion conversion;
    private final ImportReport report;
    private final FtbLocalizedText text;
    private final FtbRewardTables tables;
    private final FtbChapterConverter chapters;

    private FtbBookConverter(FtbConversion conversion) {
        this.conversion = conversion;
        this.report = conversion.report();
        this.text = new FtbLocalizedText(conversion.pack(), conversion.validator(), report);
        FtbItems items = new FtbItems(conversion.validator(), report);
        FtbSimpleRewards simple = new FtbSimpleRewards(conversion, items);
        this.tables = new FtbRewardTables(conversion, text, items, simple);
        FtbRewardConverter rewards = new FtbRewardConverter(conversion, text, simple, tables);
        FtbObjectiveConverter objectives = new FtbObjectiveConverter(conversion, text, items);
        FtbQuestConverter quests = new FtbQuestConverter(conversion, text, items, objectives, rewards);
        this.chapters = new FtbChapterConverter(conversion, text, items, quests);
    }

    static ImportResult convert(FtbPack pack, ImportOptions options) {
        String ns = options.namespace();
        ImportReport report = new ImportReport("FTB Quests import into " + ns);
        pack.errors.forEach(error -> report.unmapped("file", "", "file", "Could not be read: " + error));
        FtbConversion conversion = new FtbConversion(pack, FtbIndex.of(pack, report), FtbFileDefaults.of(pack.data), ns,
                options.validator(), options.previous(), report, new ImportIdMap(FtbQuestsImporter.ID, ns), new LinkedHashMap<>());
        return new FtbBookConverter(conversion).convert();
    }

    private ImportResult convert() {
        FtbIndex index = conversion.index();
        new FtbIdAssigner(conversion, text).assign();
        fileSettings();
        writeBook();
        index.tablesByHex.values().forEach(tables::write);
        index.chapters.forEach(chapters::write);
        Map<String, Map<String, String>> translations = translations();
        report.count("categories", index.groups.size());
        report.count("questlines", index.chapters.size());
        report.count("reward tables", tables.converted());
        ImportIdMap ids = conversion.ids();
        conversion.documents().keySet().forEach(id -> ids.documents.add(id.toString()));
        return new ImportResult(conversion.documents(), translations, ids, report);
    }

    /**
     * The lang files to write. The inline text is the primary locale and keeps its formatting. Its lang file is only
     * needed when it is not English but English exists: the game layers every language over en_us, which would
     * otherwise win.
     */
    private Map<String, Map<String, String>> translations() {
        String primaryLocale = text.primaryLocale();
        Map<String, Map<String, String>> translations = new TreeMap<>(text.lang());
        if (primaryLocale.equals("en_us") || !translations.containsKey("en_us")) {
            translations.remove(primaryLocale);
        }
        if (!translations.isEmpty()) {
            report.info("lang", "", "translations", "Wrote lang files for " + String.join(", ", translations.keySet())
                    + "; inline text uses " + primaryLocale);
        }
        return translations;
    }

    /** Reports the file level settings that have no counterpart or only an approximate one. */
    private void fileSettings() {
        JsonObject data = conversion.pack().data;
        String ns = conversion.ns();
        if (!Nbt.compounds(data, "emergency_items").isEmpty()) {
            report.unmapped("file", "", "emergency_items", "No emergency item system; use a repeatable player-scope quest with a cooldown");
        }
        if (Nbt.bool(data, "drop_loot_crates")) {
            report.info("file", "", "drop_loot_crates", "Mob drops of loot crates became crate_drops on their reward tables"
                    + " (a chance per table instead of one weighted roll per kill)");
        }
        JsonElement title = text.raw(new FtbLocalizedText.Owner("file", "0000000000000001", data), "title", "title");
        if (title != null && title.isJsonPrimitive() && !title.getAsString().isBlank()) {
            report.info("file", ns + ":book", "title", "Book title '" + FtbText.plain(title.getAsString())
                    + "' not imported: the book title is shared by all namespaces; set it in your own book file");
        }
        if (conversion.file().teamRewards()) {
            report.approximated("file", ns + ":book", "default_reward_team", "Rewards are given to each player who claims them, not once per team");
        }
        report.note("Source format: FTB Quests (SNBT). Inline text uses locale " + text.primaryLocale() + ".");
        report.note("Quests use scope: team, like FTB Quests progress; players without a team keep their own progress.");
    }

    /** The book file: the categories and the defaults every quest of the namespace inherits. */
    private void writeBook() {
        JsonObject book = new JsonObject();
        if (!conversion.index().groups.isEmpty()) {
            book.add("categories", categories());
        }
        FtbFileDefaults file = conversion.file();
        JsonObject defaults = new JsonObject();
        defaults.addProperty("scope", "team");
        String shape = FtbLayout.shape(file.shape(), report, "file", conversion.ns() + ":book");
        if (!shape.equals("circle")) {
            defaults.addProperty("shape", shape);
        }
        String claim = FtbRewardConverter.claimFor(file.autoclaim());
        if (!claim.equals("manual")) {
            defaults.addProperty("claim", claim);
        }
        if (file.flexible()) {
            defaults.addProperty("progress_before_unlock", true);
        }
        book.add("defaults", defaults);
        conversion.documents().put(conversion.id(BookParser.BOOK_FILE), book);
    }

    private JsonArray categories() {
        JsonArray categories = new JsonArray();
        for (FtbIndex.Group group : conversion.index().groups.values()) {
            JsonObject category = new JsonObject();
            category.addProperty("id", group.id());
            Identifier categoryId = conversion.id(group.id());
            JsonElement title = text.single(new FtbLocalizedText.Owner("chapter_group", group.hex(), group.nbt()), "title", "title",
                    categoryId.toString(), ParseContext.langKey("category", categoryId, "title"));
            if (title != null) {
                category.add("title", title);
            }
            category.addProperty("order", group.order());
            categories.add(category);
            if (group.nbt().has("icon")) {
                report.info("chapter_group " + group.hex(), categoryId.toString(), "icon", "Categories have no icon");
            }
        }
        return categories;
    }
}
