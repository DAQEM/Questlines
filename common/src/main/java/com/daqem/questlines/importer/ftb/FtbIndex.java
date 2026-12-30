package com.daqem.questlines.importer.ftb;

import com.daqem.questlines.importer.ImportReport;
import com.google.gson.JsonObject;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The objects of an FTB pack by their hex ids: chapter groups, chapters with their quests, and reward tables with
 * their loot crates. Objects without a valid id go to the report. Questlines ids are filled in by
 * {@link FtbIdAssigner}.
 */
final class FtbIndex {

    final Map<String, Group> groups = new LinkedHashMap<>();
    final List<Chapter> chapters = new ArrayList<>();
    final Map<String, Chapter> chaptersByHex = new HashMap<>();
    final Map<String, QuestRef> questsByHex = new HashMap<>();
    final Map<String, Table> tablesByHex = new LinkedHashMap<>();
    /** Reward tables with a loot crate, by crate string id and by table id. */
    final Map<String, Table> cratesById = new HashMap<>();

    record Group(String hex, JsonObject nbt, String id, int order) {
    }

    static final class Chapter {
        final FtbPack.File file;
        final String hex;
        @Nullable String group;
        String line;
        final List<QuestRef> quests = new ArrayList<>();

        Chapter(FtbPack.File file, String hex) {
            this.file = file;
            this.hex = hex;
        }

        JsonObject nbt() {
            return file.nbt();
        }
    }

    static final class QuestRef {
        final String hex;
        final JsonObject nbt;
        final Chapter chapter;
        String name;
        @Nullable String exclusiveGroup;
        final List<String> aliases = new ArrayList<>();

        QuestRef(String hex, JsonObject nbt, Chapter chapter) {
            this.hex = hex;
            this.nbt = nbt;
            this.chapter = chapter;
        }

        Identifier id(String ns) {
            return Identifier.fromNamespaceAndPath(ns, chapter.line + "/" + name);
        }
    }

    static final class Table {
        final String hex;
        final FtbPack.File file;
        String id;
        boolean converted;
        /** Set while the table is being written, so a crate of a table inside itself is caught. */
        boolean writing;

        Table(String hex, FtbPack.File file) {
            this.hex = hex;
            this.file = file;
        }
    }

    private FtbIndex() {
    }

    static FtbIndex of(FtbPack pack, ImportReport report) {
        FtbIndex index = new FtbIndex();
        index.addGroups(pack, report);
        index.addChapters(pack, report);
        // Chapters of the default group first, then each group in file order, like the FTB book.
        index.chapters.sort((a, b) -> Integer.compare(index.groupOrder(a), index.groupOrder(b)));
        index.addTables(pack, report);
        return index;
    }

    private void addGroups(FtbPack pack, ImportReport report) {
        int order = 0;
        for (JsonObject group : pack.groups) {
            String hex = Nbt.hex(group.get("id"));
            if (hex == null) {
                report.unmapped("chapter group", "", "chapter group", "Has no valid id");
                continue;
            }
            groups.put(hex, new Group(hex, group, "", order++));
        }
    }

    private void addChapters(FtbPack pack, ImportReport report) {
        for (FtbPack.File file : pack.chapters) {
            String hex = Nbt.hex(file.nbt().get("id"));
            if (hex == null) {
                report.unmapped("chapter " + file.name(), "", "chapter", "Has no valid id");
                continue;
            }
            Chapter chapter = new Chapter(file, hex);
            String group = Nbt.hex(file.nbt().get("group"));
            chapter.group = group != null && groups.containsKey(group) ? group : null;
            chapters.add(chapter);
            chaptersByHex.put(hex, chapter);
            for (JsonObject quest : Nbt.compounds(file.nbt(), "quests")) {
                String questHex = Nbt.hex(quest.get("id"));
                if (questHex == null) {
                    report.unmapped("chapter " + hex, "", "quest", "A quest has no valid id");
                    continue;
                }
                QuestRef ref = new QuestRef(questHex, quest, chapter);
                chapter.quests.add(ref);
                questsByHex.put(questHex, ref);
            }
        }
    }

    private void addTables(FtbPack pack, ImportReport report) {
        for (FtbPack.File file : pack.tables) {
            String hex = Nbt.hex(file.nbt().get("id"));
            if (hex == null) {
                report.unmapped("reward table " + file.name(), "", "reward table", "Has no valid id");
                continue;
            }
            Table table = new Table(hex, file);
            tablesByHex.put(hex, table);
            if (file.nbt().has("loot_crate")) {
                // A crate item names its table by the crate's string id, or by the table id when that is empty.
                String stringId = Nbt.str(Nbt.compound(file.nbt(), "loot_crate"), "string_id");
                cratesById.put(stringId.isEmpty() ? hex : stringId, table);
                cratesById.putIfAbsent(hex, table);
            }
        }
    }

    private int groupOrder(Chapter chapter) {
        return chapter.group == null ? -1 : groups.get(chapter.group).order();
    }

    /** Every quest of the pack that lists {@code required} as a dependency, in chapter order. */
    List<QuestRef> dependentsOf(QuestRef required) {
        List<QuestRef> dependents = new ArrayList<>();
        for (Chapter chapter : chapters) {
            for (QuestRef quest : chapter.quests) {
                for (String dependency : Nbt.strings(quest.nbt, "dependencies")) {
                    if (required.hex.equals(Nbt.hex(dependency))) {
                        dependents.add(quest);
                    }
                }
            }
        }
        return dependents;
    }
}
