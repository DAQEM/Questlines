package com.daqem.questlines.importer.ftb;

import com.daqem.questlines.book.parse.ParseContext;
import com.daqem.questlines.importer.ImportReport;
import com.daqem.questlines.importer.ftb.FtbIndex.Chapter;
import com.daqem.questlines.importer.ftb.FtbIndex.QuestRef;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.Identifier;

import java.util.List;
import java.util.Locale;

/**
 * Converts one FTB quest into a Questlines quest document: its text, layout, requirements, visibility and behaviour,
 * then its objectives and rewards. Values equal to the chapter's defaults are left out.
 */
final class FtbQuestConverter {

    private final FtbConversion conversion;
    private final ImportReport report;
    private final FtbLocalizedText text;
    private final FtbItems items;
    private final FtbObjectiveConverter objectives;
    private final FtbRewardConverter rewards;

    /** The quest being converted: its FTB data and id, the document being written and its chapter's defaults. */
    private record Quest(QuestRef ref, Identifier id, JsonObject json, FtbChapterDefaults defaults) {
        JsonObject nbt() {
            return ref.nbt;
        }

        String source() {
            return "quest " + ref.hex;
        }

        String target() {
            return id.toString();
        }

        FtbLocalizedText.Owner owner() {
            return new FtbLocalizedText.Owner("quest", ref.hex, ref.nbt);
        }
    }

    FtbQuestConverter(FtbConversion conversion, FtbLocalizedText text, FtbItems items, FtbObjectiveConverter objectives,
                      FtbRewardConverter rewards) {
        this.conversion = conversion;
        this.report = conversion.report();
        this.text = text;
        this.items = items;
        this.objectives = objectives;
        this.rewards = rewards;
    }

    JsonObject convert(QuestRef ref, FtbChapterDefaults defaults) {
        Identifier id = ref.id(conversion.ns());
        Quest quest = new Quest(ref, id, new JsonObject(), defaults);
        titles(quest);
        layout(quest);
        requirements(quest);
        visibility(quest);
        behaviour(quest);
        JsonElement description = text.multi(quest.owner(), "quest_desc", "description", quest.target(),
                ParseContext.langKey("quest", id, "description"));
        if (description != null) {
            quest.json().add("description", description);
        }
        JsonArray converted = objectives.objectives(quest.nbt(), id, defaults.consume());
        if (!converted.isEmpty()) {
            quest.json().add("objectives", converted);
        } else {
            report.info(quest.source(), quest.target(), "tasks", "Has no tasks: completes as soon as it unlocks");
        }
        rewards.addTo(quest.json(), quest.nbt(), id, quest.source());
        report.count("quests", 1);
        return quest.json();
    }

    private static boolean tristate(JsonObject nbt, String key, boolean fallback) {
        Boolean value = Nbt.tristate(nbt, key);
        return value != null ? value : fallback;
    }

    private void titles(Quest quest) {
        JsonElement title = text.single(quest.owner(), "title", "title", quest.target(),
                ParseContext.langKey("quest", quest.id(), "title"));
        if (title != null) {
            quest.json().add("title", title);
        }
        JsonElement subtitle = text.single(quest.owner(), "quest_subtitle", "subtitle", quest.target(),
                ParseContext.langKey("quest", quest.id(), "subtitle"));
        if (subtitle != null) {
            quest.json().add("subtitle", subtitle);
        }
        JsonElement icon = items.icon(quest.nbt(), quest.source(), quest.target());
        if (icon != null) {
            quest.json().add("icon", icon);
        }
    }

    /** Position, size and shape, and the ids the quest had in other chapters. */
    private void layout(Quest quest) {
        JsonObject nbt = quest.nbt();
        JsonObject json = quest.json();
        JsonArray position = new JsonArray();
        position.add(FtbLayout.number(Nbt.dbl(nbt, "x", 0)));
        position.add(FtbLayout.number(Nbt.dbl(nbt, "y", 0)));
        json.add("position", position);
        double size = Nbt.dbl(nbt, "size", 0);
        if (size > 0 && size != quest.defaults().size()) {
            json.add("size", FtbLayout.number(size));
        }
        String rawShape = Nbt.str(nbt, "shape");
        if (!rawShape.isEmpty() && !rawShape.equals("default")) {
            String shape = FtbLayout.shape(rawShape, report, quest.source(), quest.target());
            if (!shape.equals(quest.defaults().shape())) {
                json.addProperty("shape", shape);
            }
        }
        if (!quest.ref().aliases.isEmpty()) {
            JsonArray aliases = new JsonArray();
            quest.ref().aliases.forEach(alias -> aliases.add(conversion.ns() + ":" + alias));
            json.add("aliases", aliases);
        }
    }

    private void requirements(Quest quest) {
        QuestRef ref = quest.ref();
        JsonArray requires = new JsonArray();
        for (String dependency : Nbt.strings(ref.nbt, "dependencies")) {
            String hex = Nbt.hex(dependency);
            QuestRef required = hex == null ? null : conversion.index().questsByHex.get(hex);
            if (required != null) {
                if (required != ref) {
                    requires.add(required.chapter == ref.chapter ? required.name : required.chapter.line + "/" + required.name);
                }
                continue;
            }
            Chapter chapter = hex == null ? null : conversion.index().chaptersByHex.get(hex);
            if (chapter != null) {
                requires.add("@" + chapter.line);
                continue;
            }
            report.unmapped(quest.source(), quest.target(), "dependency " + dependency, "Not a quest or chapter of this book");
        }
        if (requires.isEmpty()) {
            return;
        }
        quest.json().add("requires", requires);
        String mode = Nbt.str(ref.nbt, "dependency_requirement");
        int min = Nbt.integer(ref.nbt, "min_required_dependencies", 0);
        if (min > 0 && min < requires.size()) {
            quest.json().addProperty("requirement_mode", "at_least:" + min);
        } else if (min <= 0 && mode.startsWith("one_") && requires.size() > 1) {
            quest.json().addProperty("requirement_mode", "any");
        }
        if (mode.endsWith("_started")) {
            quest.json().addProperty("requirement_state", "started");
        }
    }

    /** When the quest and its details are shown. */
    private void visibility(Quest quest) {
        JsonObject nbt = quest.nbt();
        FtbChapterDefaults defaults = quest.defaults();
        String visible = Nbt.bool(nbt, "invisible") ? "completed"
                : tristate(nbt, "hide_until_deps_complete", defaults.visible().equals("unlocked")) ? "unlocked"
                : tristate(nbt, nbt.has("hide_until_deps_visible") ? "hide_until_deps_visible" : "hide", defaults.visible().equals("requirements_visible")) ? "requirements_visible"
                : defaults.visible().equals("never") ? "never" : "always";
        if (!visible.equals(defaults.visible())) {
            quest.json().addProperty("visibility", visible);
        }
        if (Nbt.integer(nbt, "invisible_until_tasks", 0) > 0) {
            report.unmapped(quest.source(), quest.target(), "invisible_until_tasks", "No counterpart: the quest is shown as its other visibility settings say");
        }
        boolean hideDetails = tristate(nbt, "hide_details_until_startable", defaults.hideDetails());
        if (hideDetails != defaults.hideDetails()) {
            quest.json().addProperty("hide_details_until_unlocked", hideDetails);
        }
        if (Boolean.TRUE.equals(Nbt.tristate(nbt, "hide_text_until_complete"))) {
            report.unmapped(quest.source(), quest.target(), "hide_text_until_complete", "No counterpart; quest text is always shown");
        }
    }

    /** Optional, tags, objective order, progression, repeating and exclusive choices. */
    private void behaviour(Quest quest) {
        JsonObject nbt = quest.nbt();
        JsonObject json = quest.json();
        FtbChapterDefaults defaults = quest.defaults();
        if (Nbt.bool(nbt, "optional")) {
            json.addProperty("optional", true);
        }
        tags(quest);
        boolean sequential = tristate(nbt, "require_sequential_tasks", defaults.sequential());
        if (sequential != defaults.sequential()) {
            json.addProperty("objectives_order", sequential ? "sequential" : "any");
        }
        String progression = Nbt.str(nbt, "progression_mode");
        boolean flexible = progression.isEmpty() || progression.equals("default") ? defaults.flexible() : progression.equals("flexible");
        if (flexible != defaults.flexible()) {
            json.addProperty("progress_before_unlock", flexible);
        }
        if (tristate(nbt, "can_repeat", defaults.repeatable())) {
            int cooldown = Nbt.integer(nbt, "repeat_cooldown", 0);
            json.addProperty("repeat", cooldown > 0 ? cooldown + "s" : "1s");
            if (cooldown <= 0) {
                report.info(quest.source(), quest.target(), "can_repeat", "Repeats right after its rewards are claimed (repeat: 1s)");
            }
        }
        if (quest.ref().exclusiveGroup != null) {
            json.addProperty("exclusive_group", quest.ref().exclusiveGroup);
        }
        if (!Nbt.str(nbt, "guide_page").isEmpty()) {
            report.unmapped(quest.source(), quest.target(), "guide_page", "Guide links are not supported yet: " + Nbt.str(nbt, "guide_page"));
        }
    }

    /** FTB tags and the custom id, lowercased and without duplicates. */
    private static void tags(Quest quest) {
        List<String> tags = Nbt.strings(quest.nbt(), "tags");
        if (quest.nbt().has("custom_id")) {
            tags.add(Nbt.str(quest.nbt(), "custom_id"));
        }
        if (!tags.isEmpty()) {
            JsonArray tagArray = new JsonArray();
            tags.stream().map(tag -> tag.trim().toLowerCase(Locale.ROOT)).filter(tag -> !tag.isEmpty()).distinct().forEach(tagArray::add);
            quest.json().add("tags", tagArray);
        }
    }
}
