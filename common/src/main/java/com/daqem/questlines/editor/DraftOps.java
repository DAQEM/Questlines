package com.daqem.questlines.editor;

import com.daqem.questlines.book.Requirement;
import com.daqem.questlines.book.files.BookFormat;
import com.daqem.questlines.book.parse.BookParser;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * Editor operations on draft documents. Every method works on detached JSON and returns a sparse change set
 * ({@code id -> document}, JSON null deletes), ready for {@code DraftHistory#edit}. Keys the operation does not touch
 * are kept, so documents written by hand or by add-ons survive editing.
 */
public final class DraftOps {

    /** Clipboard marker so pasted text from elsewhere is not mistaken for quests. */
    public static final String CLIPBOARD_KEY = "questlines:clipboard";
    private static final Pattern NAME = Pattern.compile("[a-z0-9_.-]+");

    private DraftOps() {
    }

    /** Whether a document id is a quest file, not {@code book}, {@code _questline} or a reward table. */
    public static boolean isQuest(Identifier id) {
        String path = id.getPath();
        return !path.equals(BookParser.BOOK_FILE) && !path.startsWith(BookParser.REWARD_TABLES_PREFIX)
                && !path.equals(BookParser.QUESTLINE_FILE) && !path.endsWith("/" + BookParser.QUESTLINE_FILE);
    }

    /** Quest documents of a questline, sorted by id. */
    public static List<Identifier> questsIn(JsonObject files, Identifier questline) {
        List<Identifier> result = new ArrayList<>();
        for (String key : files.keySet()) {
            Identifier id = Identifier.tryParse(key);
            if (id != null && isQuest(id) && BookParser.questlineIdOf(id).equals(questline)) {
                result.add(id);
            }
        }
        result.sort(null);
        return result;
    }

    /** Every questline that has a quest or a {@code _questline} file, sorted. */
    public static List<Identifier> questlines(JsonObject files) {
        TreeSet<Identifier> result = new TreeSet<>();
        for (String key : files.keySet()) {
            Identifier id = Identifier.tryParse(key);
            if (id == null || id.getPath().equals(BookParser.BOOK_FILE) || id.getPath().startsWith(BookParser.REWARD_TABLES_PREFIX)) {
                continue;
            }
            result.add(BookParser.questlineIdOf(id));
        }
        return new ArrayList<>(result);
    }

    /**
     * The {@code [x, y]} or {@code {"x", "y"}} position of a quest. Invalid positions are reported by the parser; the
     * editor shows the quest at the origin.
     */
    public static float[] position(JsonObject doc) {
        JsonElement p = doc.get("position");
        if (p != null && p.isJsonArray() && p.getAsJsonArray().size() >= 2) {
            Float x = coordinate(p.getAsJsonArray().get(0));
            Float y = coordinate(p.getAsJsonArray().get(1));
            if (x != null && y != null) {
                return new float[]{x, y};
            }
        } else if (p != null && p.isJsonObject()) {
            JsonObject o = p.getAsJsonObject();
            Float x = o.has("x") ? coordinate(o.get("x")) : Float.valueOf(0);
            Float y = o.has("y") ? coordinate(o.get("y")) : Float.valueOf(0);
            if (x != null && y != null) {
                return new float[]{x, y};
            }
        }
        return new float[]{0, 0};
    }

    /** A number, or a string holding one, as the parser reads it; null for anything else. */
    private static @Nullable Float coordinate(JsonElement value) {
        if (!value.isJsonPrimitive()) {
            return null;
        }
        try {
            return value.getAsFloat();
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Positions are written as {@code [x, y]}, with integers when the value is whole. */
    public static JsonObject withPosition(JsonObject doc, double x, double y) {
        JsonObject copy = doc.deepCopy();
        JsonArray position = new JsonArray();
        position.add(number(x));
        position.add(number(y));
        copy.add("position", position);
        return copy;
    }

    private static JsonPrimitive number(double value) {
        double rounded = Math.round(value * 1000) / 1000.0;
        return rounded == Math.rint(rounded) ? new JsonPrimitive((long) rounded) : new JsonPrimitive(rounded);
    }

    /** Moves quests by a delta in grid units. */
    public static JsonObject move(JsonObject files, Collection<Identifier> ids, double dx, double dy, boolean snap) {
        JsonObject changes = new JsonObject();
        for (Identifier id : ids) {
            JsonObject doc = document(files, id);
            if (doc == null) {
                continue;
            }
            float[] p = position(doc);
            double x = p[0] + dx;
            double y = p[1] + dy;
            if (snap) {
                x = Math.round(x * 2) / 2.0;
                y = Math.round(y * 2) / 2.0;
            }
            changes.add(id.toString(), withPosition(doc, x, y));
        }
        return changes;
    }

    public static JsonObject document(JsonObject files, Identifier id) {
        JsonElement element = files.get(id.toString());
        return element != null && element.isJsonObject() ? element.getAsJsonObject() : null;
    }

    /** The shortest reference to {@code target} written in {@code from}: a sibling name, a path or a full id. */
    public static String reference(Identifier from, Identifier target) {
        if (!from.getNamespace().equals(target.getNamespace())) {
            return target.toString();
        }
        if (BookParser.questlineIdOf(from).equals(BookParser.questlineIdOf(target))) {
            String path = target.getPath();
            return path.substring(path.lastIndexOf('/') + 1);
        }
        return target.getPath();
    }

    /** Raw {@code requires} entries as a list, accepting the single-value shorthand. */
    public static JsonArray requires(JsonObject doc) {
        JsonElement value = doc.get("requires");
        if (value == null || value.isJsonNull()) {
            return new JsonArray();
        }
        if (value.isJsonArray()) {
            return value.getAsJsonArray().deepCopy();
        }
        JsonArray list = new JsonArray();
        list.add(value.deepCopy());
        return list;
    }

    /** Quest targets of a document's requirements; entries that do not parse are skipped. */
    public static List<Identifier> requiredQuests(Identifier id, JsonObject doc) {
        List<Identifier> result = new ArrayList<>();
        for (JsonElement entry : requires(doc)) {
            Identifier target = requiredQuest(id, entry);
            if (target != null) {
                result.add(target);
            }
        }
        return result;
    }

    private static @Nullable Identifier requiredQuest(Identifier from, JsonElement entry) {
        Requirement requirement = BookParser.tryParseRequirement(from, entry, Requirement.State.COMPLETED);
        return requirement == null || requirement.kind() == Requirement.Kind.QUESTLINE ? null : requirement.target();
    }

    /** Makes {@code to} require {@code from}. Returns no changes for self links, duplicates and missing quests. */
    public static JsonObject link(JsonObject files, Identifier from, Identifier to) {
        JsonObject changes = new JsonObject();
        JsonObject doc = document(files, to);
        if (from.equals(to) || doc == null || document(files, from) == null || requiredQuests(to, doc).contains(from)) {
            return changes;
        }
        JsonArray list = requires(doc);
        list.add(reference(to, from));
        JsonObject copy = doc.deepCopy();
        copy.add("requires", list.size() == 1 ? list.get(0) : list);
        changes.add(to.toString(), copy);
        return changes;
    }

    /** Removes every requirement of {@code to} on quest {@code from}, including objective requirements. */
    public static JsonObject unlink(JsonObject files, Identifier from, Identifier to) {
        JsonObject changes = new JsonObject();
        JsonObject doc = document(files, to);
        if (doc == null) {
            return changes;
        }
        JsonArray kept = new JsonArray();
        boolean removed = false;
        for (JsonElement entry : requires(doc)) {
            if (from.equals(requiredQuest(to, entry))) {
                removed = true;
            } else {
                kept.add(entry);
            }
        }
        if (removed) {
            JsonObject copy = doc.deepCopy();
            if (kept.isEmpty()) {
                copy.remove("requires");
            } else {
                copy.add("requires", kept);
            }
            changes.add(to.toString(), copy);
        }
        return changes;
    }

    /** A free quest id in a questline, derived from {@code base}. */
    public static Identifier freeId(JsonObject files, Identifier questline, String base, Set<Identifier> taken) {
        String name = slug(base);
        String prefix = questline.getPath() + "/";
        if (questline.getPath().equals("main")
                && files.keySet().stream().noneMatch(key -> key.startsWith(questline.getNamespace() + ":main/"))) {
            prefix = "";
        }
        for (int i = 1; ; i++) {
            Identifier id = questline.withPath(prefix + name + (i == 1 ? "" : "_" + i));
            if (!files.has(id.toString()) && !taken.contains(id)) {
                return id;
            }
        }
    }

    /** Lower-case file name from free text. */
    public static String slug(String text) {
        String slug = text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_.-]+", "_").replaceAll("^_+|_+$", "");
        return slug.isEmpty() || !NAME.matcher(slug).matches() ? "quest" : slug;
    }

    /** A new quest with a title and a checkmark objective so it is valid right away. */
    public static JsonObject create(JsonObject files, Identifier questline, double x, double y, String title, Identifier requires) {
        Identifier id = freeId(files, questline, "new_quest", Set.of());
        JsonObject doc = new JsonObject();
        doc.addProperty("title", title);
        doc = withPosition(doc, x, y);
        if (requires != null) {
            doc.addProperty("requires", reference(id, requires));
        }
        JsonArray objectives = new JsonArray();
        JsonObject checkmark = new JsonObject();
        checkmark.addProperty("type", "checkmark");
        objectives.add(checkmark);
        doc.add("objectives", objectives);
        JsonObject changes = new JsonObject();
        changes.add(id.toString(), doc);
        return changes;
    }

    /** Deletes quests and the requirements other quests had on them. */
    public static JsonObject delete(JsonObject files, Collection<Identifier> ids) {
        JsonObject changes = new JsonObject();
        JsonObject working = files.deepCopy();
        for (Identifier id : ids) {
            working.remove(id.toString());
            changes.add(id.toString(), JsonNull.INSTANCE);
        }
        for (String key : working.keySet()) {
            Identifier other = Identifier.tryParse(key);
            if (other == null || !isQuest(other)) {
                continue;
            }
            for (Identifier id : ids) {
                JsonObject unlinked = unlink(working, id, other);
                if (unlinked.has(key)) {
                    working.add(key, unlinked.get(key));
                    changes.add(key, unlinked.get(key));
                }
            }
        }
        return changes;
    }

    /**
     * Copies quests into a questline at an offset. Requirements between copied quests point to the copies; other
     * requirements are kept as full ids so they still resolve from another questline.
     */
    public static JsonObject copy(Map<Identifier, JsonObject> quests, JsonObject files, Identifier questline, double dx, double dy) {
        Map<Identifier, Identifier> renamed = new LinkedHashMap<>();
        Set<Identifier> taken = new HashSet<>();
        for (Identifier id : quests.keySet()) {
            String path = id.getPath();
            Identifier fresh = freeId(files, questline, path.substring(path.lastIndexOf('/') + 1), taken);
            taken.add(fresh);
            renamed.put(id, fresh);
        }
        JsonObject changes = new JsonObject();
        quests.forEach((id, doc) -> {
            Identifier fresh = renamed.get(id);
            JsonObject copy = doc.deepCopy();
            copy.remove("aliases");
            float[] p = position(doc);
            copy = withPosition(copy, p[0] + dx, p[1] + dy);
            JsonArray requires = new JsonArray();
            for (JsonElement entry : requires(doc)) {
                Identifier target = requiredQuest(id, entry);
                requires.add(target == null ? entry : retarget(fresh, entry, renamed.getOrDefault(target, target)));
            }
            if (!requires.isEmpty()) {
                copy.add("requires", requires);
            }
            changes.add(fresh.toString(), copy);
        });
        return changes;
    }

    /** What {@link #moveToQuestline} changes, and the new ids of the moved quests in the order they were given. */
    public record Moved(JsonObject changes, List<Identifier> fresh) {
    }

    /**
     * Moves quests to another questline: they are copied there under free ids and deleted where they were, and
     * requirements other quests had on them are rewritten in place to the copies, keeping objective and state parts.
     */
    public static Moved moveToQuestline(JsonObject files, Map<Identifier, JsonObject> quests, Identifier questline) {
        JsonObject copied = copy(quests, files, questline, 0, 0);
        List<Identifier> old = List.copyOf(quests.keySet());
        List<Identifier> fresh = copied.keySet().stream().map(Identifier::parse).toList();
        JsonObject changes = new JsonObject();
        old.forEach(id -> changes.add(id.toString(), JsonNull.INSTANCE));
        copied.entrySet().forEach(e -> changes.add(e.getKey(), e.getValue()));
        for (String key : files.keySet()) {
            Identifier other = Identifier.tryParse(key);
            JsonObject doc = other == null ? null : document(files, other);
            if (doc == null || old.contains(other) || !isQuest(other)) {
                continue;
            }
            JsonArray requires = new JsonArray();
            boolean changed = false;
            for (JsonElement entry : requires(doc)) {
                int moved = old.indexOf(requiredQuest(other, entry));
                requires.add(moved < 0 ? entry : retarget(other, entry, fresh.get(moved)));
                changed |= moved >= 0;
            }
            if (changed) {
                JsonObject copy = doc.deepCopy();
                copy.add("requires", requires.size() == 1 && !doc.get("requires").isJsonArray() ? requires.get(0) : requires);
                changes.add(key, copy);
            }
        }
        return new Moved(changes, fresh);
    }

    /**
     * A requirement {@code entry} written in {@code from}, rewritten to require {@code target} in the same form: an
     * objective ({@code quest#objective}) or the state and other keys of an object entry stay as they were.
     */
    private static JsonElement retarget(Identifier from, JsonElement entry, Identifier target) {
        String ref = reference(from, target);
        if (entry.isJsonPrimitive()) {
            return new JsonPrimitive(withQuest(entry.getAsString(), ref));
        }
        JsonObject copy = entry.getAsJsonObject().deepCopy();
        String key = copy.has("quest") ? "quest" : "objective";
        copy.addProperty(key, withQuest(copy.get(key).getAsString(), ref));
        return copy;
    }

    /** {@code raw} with its quest reference, the part before any {@code #objective}, replaced by {@code ref}. */
    private static String withQuest(String raw, String ref) {
        int hash = raw.indexOf('#');
        return hash >= 0 ? ref + raw.substring(hash) : ref;
    }

    /** Clipboard text for quests, keyed by their full id, as YAML that also pastes into files and chat. */
    public static String clipboard(JsonObject files, Collection<Identifier> ids) {
        JsonObject quests = new JsonObject();
        for (Identifier id : ids) {
            JsonObject doc = document(files, id);
            if (doc != null) {
                quests.add(id.toString(), doc.deepCopy());
            }
        }
        JsonObject root = new JsonObject();
        root.add(CLIPBOARD_KEY, quests);
        return BookFormat.yaml(root);
    }

    /** Parses clipboard text (YAML or JSON), or returns an empty map for anything else. */
    public static Map<Identifier, JsonObject> parseClipboard(String text) {
        Map<Identifier, JsonObject> result = new LinkedHashMap<>();
        try {
            String trimmed = text.trim();
            JsonObject root = BookFormat.read(trimmed.startsWith("{") ? "clipboard.json" : "clipboard.yaml", trimmed);
            if (!root.has(CLIPBOARD_KEY) || !root.get(CLIPBOARD_KEY).isJsonObject()) {
                return result;
            }
            root.getAsJsonObject(CLIPBOARD_KEY).entrySet().forEach(entry -> {
                Identifier id = Identifier.tryParse(entry.getKey());
                if (id != null && entry.getValue().isJsonObject()) {
                    result.put(id, entry.getValue().getAsJsonObject());
                }
            });
        } catch (RuntimeException ignored) {
            // Not quest clipboard text.
        }
        return result;
    }

    /** Sets or removes ({@code value == null}) a top-level property. */
    public static JsonObject set(JsonObject files, Identifier id, String key, JsonElement value) {
        JsonObject changes = new JsonObject();
        JsonObject doc = document(files, id);
        if (doc == null) {
            return changes;
        }
        JsonObject copy = doc.deepCopy();
        if (value == null || value.isJsonNull()) {
            copy.remove(key);
        } else {
            copy.add(key, value.deepCopy());
        }
        changes.add(id.toString(), copy);
        return changes;
    }

    /** Replaces an element of a list property ({@code objectives}, {@code rewards}); null removes it. */
    public static JsonObject setListEntry(JsonObject files, Identifier id, String key, int index, JsonObject value) {
        JsonObject doc = document(files, id);
        if (doc == null) {
            return new JsonObject();
        }
        JsonArray list = doc.has(key) && doc.get(key).isJsonArray() ? doc.getAsJsonArray(key).deepCopy() : new JsonArray();
        if (value == null) {
            if (index >= 0 && index < list.size()) {
                list.remove(index);
            }
        } else if (index >= 0 && index < list.size()) {
            list.set(index, value.deepCopy());
        } else {
            list.add(value.deepCopy());
        }
        return set(files, id, key, list.isEmpty() ? null : list);
    }

    /** Moves an element of a list property by {@code offset} places. */
    public static JsonObject moveListEntry(JsonObject files, Identifier id, String key, int index, int offset) {
        JsonObject doc = document(files, id);
        if (doc == null || !doc.has(key) || !doc.get(key).isJsonArray()) {
            return new JsonObject();
        }
        JsonArray list = doc.getAsJsonArray(key).deepCopy();
        int target = index + offset;
        if (index < 0 || index >= list.size() || target < 0 || target >= list.size()) {
            return new JsonObject();
        }
        JsonElement moved = list.remove(index);
        List<JsonElement> elements = new ArrayList<>(list.asList());
        elements.add(target, moved);
        JsonArray result = new JsonArray();
        elements.forEach(result::add);
        return set(files, id, key, result);
    }

    /** Ids of quests whose requirements point at any of {@code ids}, for highlighting dependents. */
    public static Map<Identifier, List<Identifier>> dependents(JsonObject files) {
        Map<Identifier, List<Identifier>> result = new HashMap<>();
        for (String key : files.keySet()) {
            Identifier id = Identifier.tryParse(key);
            JsonObject doc = id == null ? null : document(files, id);
            if (doc == null || !isQuest(id)) {
                continue;
            }
            for (Identifier target : requiredQuests(id, doc)) {
                result.computeIfAbsent(target, t -> new ArrayList<>()).add(id);
            }
        }
        return result;
    }
}
