package com.daqem.questlines.editor;

import com.daqem.questlines.book.parse.BookParser;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Bulk quest generation for the editor (FEATURES.md §7.5): one quest per item, laid out in a row or a grid, optionally
 * chained so each quest requires the previous one. Works on detached JSON like {@link DraftOps} and returns a sparse
 * change set, so applying it is one undo step.
 *
 * <p>Quest ids are the item's path as a file name ({@code minecraft:iron_ingot} becomes {@code iron_ingot}), made unique
 * in the questline with {@code _2}, {@code _3}... Titles come from the caller (the item's display name), and each quest
 * gets the item as its icon and one objective of the chosen type.</p>
 */
public final class BulkGenerator {

    /** Upper bound of quests generated at once, so a huge tag cannot flood the draft. */
    public static final int MAX_QUESTS = 256;
    /** Grid units between generated quests. */
    public static final double SPACING = 2;

    /** The objective each generated quest gets. */
    public enum ObjectiveType {
        HAVE_ITEM("have_item"),
        SUBMIT_ITEM("submit_item"),
        CRAFT("craft");

        public final String type;

        ObjectiveType(String type) {
            this.type = type;
        }

        public static ObjectiveType byType(String type) {
            for (ObjectiveType value : values()) {
                if (value.type.equals(type)) {
                    return value;
                }
            }
            return HAVE_ITEM;
        }
    }

    /** One item to make a quest for. {@code count} below 1 counts as 1. */
    public record Entry(String item, String title, int count) {
    }

    /**
     * @param columns quests per row; 0 or less lays everything out in one row
     * @param chain   whether each quest requires the previous one
     * @param after   a quest the first generated quest requires when chaining, or null
     * @param count   objective count for every quest, or 0 to use each entry's own count
     */
    public record Options(ObjectiveType objective, int columns, boolean chain, double x, double y,
                          @Nullable Identifier after, int count) {
    }

    private BulkGenerator() {
    }

    /** Collapses duplicate items, summing counts and keeping the first title and position, and caps the list. */
    public static List<Entry> merge(List<Entry> entries) {
        Map<String, Entry> merged = new LinkedHashMap<>();
        for (Entry entry : entries) {
            if (entry.item() == null || entry.item().isBlank()) {
                continue;
            }
            merged.merge(entry.item(), entry, (a, b) -> new Entry(a.item(), a.title(), Math.max(1, a.count()) + Math.max(1, b.count())));
            if (merged.size() >= MAX_QUESTS) {
                break;
            }
        }
        return new ArrayList<>(merged.values());
    }

    /** Grid position of the {@code index}-th generated quest. */
    public static double[] position(Options options, int index) {
        int column = options.columns() <= 0 ? index : index % options.columns();
        int row = options.columns() <= 0 ? 0 : index / options.columns();
        return new double[]{options.x() + column * SPACING, options.y() + row * SPACING};
    }

    /**
     * Where generation starts by default: right of an anchor quest, or right of everything already in the questline,
     * or the origin for an empty questline.
     */
    public static double[] start(JsonObject files, Identifier questline, @Nullable Identifier anchor) {
        if (anchor != null) {
            JsonObject doc = DraftOps.document(files, anchor);
            if (doc != null) {
                float[] p = DraftOps.position(doc);
                return new double[]{p[0] + SPACING, p[1]};
            }
        }
        List<Identifier> quests = DraftOps.questsIn(files, questline);
        if (quests.isEmpty()) {
            return new double[]{0, 0};
        }
        double maxX = -Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        for (Identifier id : quests) {
            float[] p = DraftOps.position(DraftOps.document(files, id));
            maxX = Math.max(maxX, p[0]);
            minY = Math.min(minY, p[1]);
        }
        return new double[]{Math.round(maxX) + SPACING, Math.round(minY)};
    }

    /** The file name a generated quest for {@code item} starts from. */
    public static String baseName(String item) {
        Identifier id = Identifier.tryParse(item.startsWith("#") ? item.substring(1) : item);
        String path = id == null ? item : id.getPath();
        return DraftOps.slug(path.substring(path.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT));
    }

    /**
     * The quests for {@code entries} as a change set. A missing {@code _questline} document is added with a title made
     * from the questline's path, so a new questline id can be typed in.
     */
    public static JsonObject generate(JsonObject files, Identifier questline, List<Entry> entries, Options options) {
        JsonObject changes = new JsonObject();
        Identifier lineFile = questline.withSuffix("/" + BookParser.QUESTLINE_FILE);
        if (!DraftOps.questlines(files).contains(questline)) {
            JsonObject line = new JsonObject();
            line.addProperty("title", title(questline.getPath()));
            changes.add(lineFile.toString(), line);
        }
        Set<Identifier> taken = new HashSet<>();
        Identifier previous = options.chain() && options.after() != null && DraftOps.document(files, options.after()) != null
                ? options.after() : null;
        List<Entry> list = merge(entries);
        for (int i = 0; i < list.size(); i++) {
            Entry entry = list.get(i);
            Identifier id = DraftOps.freeId(files, questline, baseName(entry.item()), taken);
            taken.add(id);
            double[] p = position(options, i);
            JsonObject doc = new JsonObject();
            doc.addProperty("title", entry.title() == null || entry.title().isBlank() ? title(baseName(entry.item())) : entry.title());
            doc.addProperty("icon", entry.item());
            doc = DraftOps.withPosition(doc, p[0], p[1]);
            if (previous != null) {
                doc.addProperty("requires", DraftOps.reference(id, previous));
            }
            JsonArray objectives = new JsonArray();
            JsonObject objective = new JsonObject();
            objective.addProperty("type", options.objective().type);
            objective.addProperty("item", entry.item());
            int count = options.count() > 0 ? options.count() : Math.max(1, entry.count());
            if (count > 1) {
                objective.addProperty("count", count);
            }
            objectives.add(objective);
            doc.add("objectives", objectives);
            changes.add(id.toString(), doc);
            if (options.chain()) {
                previous = id;
            }
        }
        return changes;
    }

    /** "iron_ingot" as "Iron Ingot", for questline titles and items without a name. */
    static String title(String path) {
        String name = path.substring(path.lastIndexOf('/') + 1);
        StringBuilder title = new StringBuilder();
        for (String word : name.split("[_.-]+")) {
            if (!word.isEmpty()) {
                if (!title.isEmpty()) {
                    title.append(' ');
                }
                title.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
            }
        }
        return title.isEmpty() ? name : title.toString();
    }
}
