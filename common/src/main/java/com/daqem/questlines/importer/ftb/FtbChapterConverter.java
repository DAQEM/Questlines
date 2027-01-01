package com.daqem.questlines.importer.ftb;

import com.daqem.questlines.book.parse.BookParser;
import com.daqem.questlines.book.parse.ParseContext;
import com.daqem.questlines.importer.ImportReport;
import com.daqem.questlines.importer.ftb.FtbIndex.Chapter;
import com.daqem.questlines.importer.ftb.FtbIndex.QuestRef;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.Identifier;

import java.util.List;

/**
 * Converts one FTB chapter into a questline: its {@code questline} document with the defaults its quests inherit, the
 * exclusive choices between its quests, and a document per quest.
 */
final class FtbChapterConverter {

    private final FtbConversion conversion;
    private final ImportReport report;
    private final FtbLocalizedText text;
    private final FtbItems items;
    private final FtbQuestConverter quests;

    FtbChapterConverter(FtbConversion conversion, FtbLocalizedText text, FtbItems items, FtbQuestConverter quests) {
        this.conversion = conversion;
        this.report = conversion.report();
        this.text = text;
        this.items = items;
        this.quests = quests;
    }

    void write(Chapter chapter) {
        FtbChapterDefaults defaults = FtbChapterDefaults.of(chapter, conversion);
        conversion.documents().put(conversion.id(chapter.line + "/" + BookParser.QUESTLINE_FILE), questline(chapter, defaults));
        exclusiveGroups(chapter);
        for (QuestRef quest : chapter.quests) {
            conversion.documents().put(quest.id(conversion.ns()), quests.convert(quest, defaults));
        }
    }

    private JsonObject questline(Chapter chapter, FtbChapterDefaults defaults) {
        JsonObject nbt = chapter.nbt();
        Identifier lineId = conversion.id(chapter.line);
        String target = lineId.toString();
        String source = "chapter " + chapter.hex;
        FtbLocalizedText.Owner owner = new FtbLocalizedText.Owner("chapter", chapter.hex, nbt);

        JsonObject line = new JsonObject();
        JsonElement title = text.single(owner, "title", "title", target, ParseContext.langKey("questline", lineId, "title"));
        if (title != null) {
            line.add("title", title);
        }
        JsonElement icon = items.icon(nbt, source, target);
        if (icon != null) {
            line.add("icon", icon);
        }
        line.addProperty("order", Nbt.integer(nbt, "order_index", 0));
        if (chapter.group != null) {
            line.addProperty("category", conversion.index().groups.get(chapter.group).id());
        }
        JsonElement description = text.multi(owner, "chapter_subtitle", "subtitle", target,
                ParseContext.langKey("questline", lineId, "description"));
        if (description != null) {
            line.add("description", description);
        }
        String focus = Nbt.hex(nbt.get("autofocus_id"));
        if (focus != null) {
            QuestRef focused = conversion.index().questsByHex.get(focus);
            if (focused != null && focused.chapter == chapter) {
                line.addProperty("focus", focused.name);
            }
        }
        JsonObject lineDefaults = lineDefaults(defaults);
        if (!lineDefaults.isEmpty()) {
            line.add("defaults", lineDefaults);
        }
        reportUnsupported(nbt, source, target);
        return line;
    }

    /** The chapter defaults that differ from the book's. */
    private JsonObject lineDefaults(FtbChapterDefaults defaults) {
        FtbFileDefaults file = conversion.file();
        JsonObject lineDefaults = new JsonObject();
        String bookShape = FtbLayout.shape(file.shape(), report, "file", conversion.ns() + ":book");
        if (!defaults.shape().equals(bookShape)) {
            lineDefaults.addProperty("shape", defaults.shape());
        }
        if (defaults.size() != 1.0) {
            lineDefaults.add("size", FtbLayout.number(defaults.size()));
        }
        if (!defaults.visible().equals("always")) {
            lineDefaults.addProperty("visibility", defaults.visible());
        }
        if (defaults.hideDetails()) {
            lineDefaults.addProperty("hide_details_until_unlocked", true);
        }
        if (defaults.sequential()) {
            lineDefaults.addProperty("objectives_order", "sequential");
        }
        if (defaults.flexible() != file.flexible()) {
            lineDefaults.addProperty("progress_before_unlock", defaults.flexible());
        }
        return lineDefaults;
    }

    private void reportUnsupported(JsonObject nbt, String source, String target) {
        if (Nbt.bool(nbt, "always_invisible")) {
            report.approximated(source, target, "always_invisible", "Its quests are never shown in the book (visibility: never) but still count");
        }
        if (Nbt.bool(nbt, "hide_text_until_complete")) {
            report.unmapped(source, target, "hide_text_until_complete", "No counterpart; quest text is always shown");
        }
        List<JsonObject> images = Nbt.compounds(nbt, "images");
        if (!images.isEmpty()) {
            report.unmapped(source, target, "images", images.size() + " chapter image(s): image decorations are not supported yet");
        }
        for (JsonObject link : Nbt.compounds(nbt, "quest_links")) {
            String linked = Nbt.hex(link.get("linked_quest"));
            QuestRef quest = linked == null ? null : conversion.index().questsByHex.get(linked);
            report.unmapped("quest_link " + Nbt.hex(link.get("id")), target, "quest link",
                    "Linked nodes are not supported yet" + (quest != null ? "; the quest stays in " + conversion.ns() + ":" + quest.chapter.line : ""));
        }
    }

    /** Exclusive groups come from {@code max_completable_dependents} on the required quest. */
    private void exclusiveGroups(Chapter chapter) {
        for (QuestRef quest : chapter.quests) {
            int max = Nbt.integer(quest.nbt, "max_completable_dependents", 0);
            if (max == 1) {
                List<QuestRef> dependents = conversion.index().dependentsOf(quest);
                if (dependents.size() > 1) {
                    joinExclusiveGroup(quest.chapter.line + "_" + quest.name, dependents);
                }
            } else if (max > 1) {
                report.unmapped("quest " + quest.hex, quest.id(conversion.ns()).toString(), "max_completable_dependents",
                        "Only 1 can be mapped (to an exclusive group); " + max + " of its dependents may be completed in FTB Quests");
            }
        }
    }

    private void joinExclusiveGroup(String group, List<QuestRef> dependents) {
        for (QuestRef dependent : dependents) {
            if (dependent.exclusiveGroup != null && !dependent.exclusiveGroup.equals(group)) {
                report.approximated("quest " + dependent.hex, dependent.id(conversion.ns()).toString(), "exclusive_group",
                        "Belongs to more than one mutually exclusive choice; kept " + dependent.exclusiveGroup);
            } else {
                dependent.exclusiveGroup = group;
            }
        }
    }
}
