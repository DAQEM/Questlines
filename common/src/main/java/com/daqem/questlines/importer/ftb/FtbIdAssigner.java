package com.daqem.questlines.importer.ftb;

import com.daqem.questlines.book.parse.BookParser;
import com.daqem.questlines.importer.ImportIdMap;
import com.daqem.questlines.importer.ImportIds;
import com.daqem.questlines.importer.ftb.FtbIndex.Chapter;
import com.daqem.questlines.importer.ftb.FtbIndex.Group;
import com.daqem.questlines.importer.ftb.FtbIndex.QuestRef;
import com.daqem.questlines.importer.ftb.FtbIndex.Table;
import com.google.gson.JsonObject;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

/**
 * Gives every category, questline, quest and reward table of the index its Questlines id. Ids from an earlier import
 * into the same namespace are kept first, so re-importing keeps them even if titles changed or new objects would now
 * take them; the rest are made from file names and titles.
 */
final class FtbIdAssigner {

    private static final String SCOPE_CATEGORY = "category";
    private static final String SCOPE_LINE = "questline";
    private static final String SCOPE_TABLE = "reward_table";

    private final FtbConversion conversion;
    private final FtbIndex index;
    private final FtbLocalizedText text;
    private final @Nullable ImportIdMap previous;
    private final ImportIdMap ids;
    private final ImportIds names = new ImportIds();

    FtbIdAssigner(FtbConversion conversion, FtbLocalizedText text) {
        this.conversion = conversion;
        this.index = conversion.index();
        this.text = text;
        this.previous = conversion.previous();
        this.ids = conversion.ids();
    }

    void assign() {
        categories();
        questlines();
        quests();
        tables();
    }

    private void categories() {
        index.groups.replaceAll((hex, group) -> {
            String old = previousPath(previous == null ? null : previous.categories.get(hex));
            String id = old != null && old.matches("[a-z0-9_]+") && names.reserve(SCOPE_CATEGORY, old) ? old : null;
            return new Group(hex, group.nbt(), id == null ? "" : id, group.order());
        });
        index.groups.replaceAll((hex, group) -> group.id().isEmpty()
                ? new Group(hex, group.nbt(), names.allocate(SCOPE_CATEGORY, ImportIds.slug(plainTitle("chapter_group", hex, group.nbt()), "group")), group.order())
                : group);
        index.groups.values().forEach(group -> ids.categories.put(group.hex(), conversion.id(group.id()).toString()));
    }

    private void questlines() {
        for (Chapter chapter : index.chapters) {
            String old = previousPath(previous == null ? null : previous.questlines.get(chapter.hex));
            if (old != null && !old.contains("/") && !ImportIds.RESERVED_FOLDERS.contains(old) && names.reserve(SCOPE_LINE, old)) {
                chapter.line = old;
            }
        }
        for (Chapter chapter : index.chapters) {
            if (chapter.line == null) {
                String base = ImportIds.slug(chapter.file.name(), "");
                if (base.isEmpty()) {
                    base = ImportIds.slug(plainTitle("chapter", chapter.hex, chapter.nbt()), "chapter");
                }
                if (ImportIds.RESERVED_FOLDERS.contains(base)) {
                    base = base + "_chapter";
                }
                chapter.line = names.allocate(SCOPE_LINE, base);
            }
            ids.questlines.put(chapter.hex, conversion.id(chapter.line).toString());
        }
    }

    private void quests() {
        for (QuestRef quest : index.questsByHex.values()) {
            String old = previousPath(previous == null ? null : previous.quests.get(quest.hex));
            if (old == null) {
                continue;
            }
            int slash = old.lastIndexOf('/');
            String oldLine = slash < 0 ? "" : old.substring(0, slash);
            String oldName = old.substring(slash + 1);
            if (oldLine.equals(quest.chapter.line) && names.reserve(questScope(quest.chapter), oldName)) {
                quest.name = oldName;
            } else {
                // The quest moved to another chapter: keep its old id as an alias so progress follows it.
                quest.aliases.add(old);
            }
        }
        for (Chapter chapter : index.chapters) {
            for (QuestRef quest : chapter.quests) {
                if (quest.name == null) {
                    quest.name = names.allocate(questScope(chapter), ImportIds.slug(questBaseName(quest), "quest"));
                }
                ids.quests.put(quest.hex, quest.id(conversion.ns()).toString());
            }
        }
    }

    private void tables() {
        for (Table table : index.tablesByHex.values()) {
            String old = previousPath(previous == null ? null : previous.rewardTables.get(table.hex));
            if (old != null && old.startsWith(BookParser.REWARD_TABLES_PREFIX)) {
                old = old.substring(BookParser.REWARD_TABLES_PREFIX.length());
            }
            if (old != null && !old.contains("/") && names.reserve(SCOPE_TABLE, old)) {
                table.id = old;
            }
        }
        for (Table table : index.tablesByHex.values()) {
            if (table.id == null) {
                String base = ImportIds.slug(table.file.name(), "");
                if (base.isEmpty() || base.equals(table.hex.toLowerCase(Locale.ROOT))) {
                    base = ImportIds.slug(plainTitle("reward_table", table.hex, table.file.nbt()), "table");
                }
                table.id = names.allocate(SCOPE_TABLE, base);
            }
            ids.rewardTables.put(table.hex, conversion.id(table.id).toString());
        }
    }

    private static String questScope(Chapter chapter) {
        return "quest:" + chapter.line;
    }

    private String plainTitle(String type, String hex, JsonObject nbt) {
        return text.plainTitle(new FtbLocalizedText.Owner(type, hex, nbt));
    }

    /** The path of an id from an earlier import into the same namespace, or null. */
    private @Nullable String previousPath(@Nullable String id) {
        if (id == null) {
            return null;
        }
        Identifier parsed = Identifier.tryParse(id);
        return parsed != null && parsed.getNamespace().equals(conversion.ns()) ? parsed.getPath() : null;
    }

    /** The quest's title, or what FTB would show without one: its first task's target. */
    private String questBaseName(QuestRef quest) {
        String title = plainTitle("quest", quest.hex, quest.nbt);
        if (!title.isBlank()) {
            return title;
        }
        List<JsonObject> tasks = Nbt.compounds(quest.nbt, "tasks");
        if (!tasks.isEmpty()) {
            return FtbObjectiveConverter.taskBaseName(tasks.getFirst());
        }
        return "quest";
    }
}
