package com.daqem.questlines.importer.ftb;

import com.daqem.questlines.importer.ImportIdMap;
import com.daqem.questlines.importer.ImportReport;
import com.daqem.questlines.importer.ImportValidator;
import com.daqem.questlines.importer.snbt.Snbt;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashMap;

/**
 * Builds an {@link FtbPack} in memory from SNBT snippets and wraps it in an {@link FtbConversion}, so each part of the
 * FTB converter can be tested on its own without files on disk. Objects use the target namespace {@code pack}.
 */
final class FtbFixture {

    final FtbPack pack = new FtbPack();
    ImportValidator validator = ImportValidator.ACCEPT_ALL;
    @Nullable ImportIdMap previous;
    final ImportReport report = new ImportReport("test");

    static JsonObject snbt(String text) {
        return Snbt.parse(text);
    }

    FtbFixture data(String text) {
        pack.data = snbt(text);
        return this;
    }

    FtbFixture group(String text) {
        pack.groups.add(snbt(text));
        return this;
    }

    FtbFixture chapter(String name, String text) {
        pack.chapters.add(new FtbPack.File(name, snbt(text)));
        return this;
    }

    FtbFixture table(String name, String text) {
        pack.tables.add(new FtbPack.File(name, snbt(text)));
        return this;
    }

    FtbFixture lang(String locale, String key, String value) {
        pack.lang.computeIfAbsent(locale, ignored -> new LinkedHashMap<>()).put(key, new JsonPrimitive(value));
        return this;
    }

    FtbFixture lang(String locale, String key, JsonElement value) {
        pack.lang.computeIfAbsent(locale, ignored -> new LinkedHashMap<>()).put(key, value);
        return this;
    }

    /** Indexes the pack and starts a conversion of it; ids are not assigned yet. */
    FtbConversion conversion() {
        return new FtbConversion(pack, FtbIndex.of(pack, report), FtbFileDefaults.of(pack.data), "pack", validator,
                previous, report, new ImportIdMap(FtbQuestsImporter.ID, "pack"), new LinkedHashMap<>());
    }

    /** A conversion whose ids are assigned, as the converter parts expect. */
    FtbConversion assigned() {
        FtbConversion conversion = conversion();
        new FtbIdAssigner(conversion, text(conversion)).assign();
        return conversion;
    }

    /** The converter parts of an assigned conversion, wired like {@link FtbBookConverter} wires them. */
    record Parts(FtbConversion conversion, FtbLocalizedText text, FtbItems items, FtbSimpleRewards simple,
                 FtbRewardTables tables, FtbRewardConverter rewards, FtbObjectiveConverter objectives,
                 FtbQuestConverter quests, FtbChapterConverter chapters) {

        FtbIndex index() {
            return conversion.index();
        }

        /** A converted document by its path in the {@code pack} namespace. */
        JsonObject document(String path) {
            JsonObject document = conversion.documents().get(conversion.id(path));
            if (document == null) {
                throw new AssertionError("No document " + path + " in " + conversion.documents().keySet());
            }
            return document;
        }
    }

    Parts parts() {
        FtbConversion conversion = conversion();
        FtbLocalizedText text = text(conversion);
        new FtbIdAssigner(conversion, text).assign();
        FtbItems items = new FtbItems(conversion.validator(), report);
        FtbSimpleRewards simple = new FtbSimpleRewards(conversion, items);
        FtbRewardTables tables = new FtbRewardTables(conversion, text, items, simple);
        FtbRewardConverter rewards = new FtbRewardConverter(conversion, text, simple, tables);
        FtbObjectiveConverter objectives = new FtbObjectiveConverter(conversion, text, items);
        FtbQuestConverter quests = new FtbQuestConverter(conversion, text, items, objectives, rewards);
        FtbChapterConverter chapters = new FtbChapterConverter(conversion, text, items, quests);
        return new Parts(conversion, text, items, simple, tables, rewards, objectives, quests, chapters);
    }

    FtbLocalizedText text(FtbConversion conversion) {
        return new FtbLocalizedText(conversion.pack(), conversion.validator(), conversion.report());
    }

    /** Whether the report has an entry of that severity whose source and property match. */
    static boolean reported(ImportReport report, ImportReport.Severity severity, String source, String what) {
        return report.entries().stream().anyMatch(entry -> entry.severity() == severity
                && entry.sourceId().equals(source) && entry.what().contains(what));
    }

    /** The reason of the only entry about {@code what}. */
    static String reason(ImportReport report, String what) {
        return report.entries().stream().filter(entry -> entry.what().equals(what)).map(ImportReport.Entry::reason)
                .findFirst().orElseThrow(() -> new AssertionError("No report entry for " + what + " in " + report.entries()));
    }
}
