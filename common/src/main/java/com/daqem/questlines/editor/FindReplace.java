package com.daqem.questlines.editor;

import com.daqem.questlines.book.parse.BookParser;
import com.google.gson.JsonArray;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Find and replace across the draft book, in three modes:
 * <ul>
 *     <li>{@link Mode#TEXT}: substrings of player-facing text ({@link QuestRefs#TEXT_KEYS}) at any depth;</li>
 *     <li>{@link Mode#ITEM}: an item id wherever it is written as a value (also in lists and item objects) and in
 *     {@code {item:...}} text tokens;</li>
 *     <li>{@link Mode#QUEST}: renames a quest id. The document moves to the new id with the old id added to its
 *     {@code aliases} (so progress survives) and every reference in the book follows.</li>
 * </ul>
 * {@link #run} returns a preview of every change and the document changes, applied by the editor as one undo step.
 */
public final class FindReplace {

    public enum Mode { TEXT, ITEM, QUEST }

    /** One change: the document, the field path inside it, the old and the new value. */
    public record Match(Identifier document, String path, String before, String after) {
    }

    /** The preview and the changes; {@code error} is a translation key when the input is invalid. */
    public record Result(List<Match> matches, JsonObject changes, @Nullable String error) {
        static Result error(String key) {
            return new Result(List.of(), new JsonObject(), key);
        }
    }

    /** Keys whose values are never item ids even when they look like one. */
    private static final Set<String> NOT_ITEMS = Set.of("type", "block", "blocks", "entity", "entities", "biome",
            "dimension", "structure", "advancement", "quest", "requires", "focus", "stage", "effect", "loot_table",
            "table", "command", "aliases", "action", "category", "criterion", "stat", "stat_type");
    private static final Pattern ITEM_TOKEN = Pattern.compile("\\{item:([^}]+)}");

    private FindReplace() {
    }

    public static Result run(JsonObject files, Mode mode, String find, String replace, boolean matchCase) {
        if (find.isEmpty()) {
            return new Result(List.of(), new JsonObject(), null);
        }
        return switch (mode) {
            case TEXT -> text(files, find, replace, matchCase);
            case ITEM -> item(files, find, replace);
            case QUEST -> quest(files, find, replace);
        };
    }

    private static List<Identifier> documents(JsonObject files) {
        List<Identifier> ids = new ArrayList<>();
        for (String key : files.keySet()) {
            Identifier id = Identifier.tryParse(key);
            if (id != null && files.get(key).isJsonObject()) {
                ids.add(id);
            }
        }
        ids.sort(null);
        return ids;
    }

    // ------------------------------------------------------------------ text

    private static Result text(JsonObject files, String find, String replace, boolean matchCase) {
        Pattern pattern = Pattern.compile(Pattern.quote(find), matchCase ? 0 : Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
        List<Match> matches = new ArrayList<>();
        JsonObject changes = new JsonObject();
        for (Identifier id : documents(files)) {
            JsonObject doc = files.getAsJsonObject(id.toString()).deepCopy();
            int before = matches.size();
            JsonStrings.walk(doc, value -> {
                if (!value.below(QuestRefs.TEXT_KEYS)) {
                    return null;
                }
                String after = replaceText(value.text(), pattern, replace);
                if (after.equals(value.text())) {
                    return null;
                }
                matches.add(new Match(id, value.path(), value.text(), after));
                return after;
            });
            if (matches.size() > before) {
                changes.add(id.toString(), doc);
            }
        }
        return new Result(matches, changes, null);
    }

    /** Link targets ({@code [[quest}) and tokens ({@code {item:...}}) are ids, so text replacement skips them. */
    private static final Pattern PROTECTED = Pattern.compile("\\[\\[[^\\]|]+|\\{[^}]*}");

    static String replaceText(String text, Pattern pattern, String replace) {
        StringBuilder out = new StringBuilder();
        Matcher protectedPart = PROTECTED.matcher(text);
        int start = 0;
        while (protectedPart.find()) {
            out.append(pattern.matcher(text.substring(start, protectedPart.start())).replaceAll(Matcher.quoteReplacement(replace)));
            out.append(protectedPart.group());
            start = protectedPart.end();
        }
        out.append(pattern.matcher(text.substring(start)).replaceAll(Matcher.quoteReplacement(replace)));
        return out.toString();
    }

    // ------------------------------------------------------------------ items

    /** {@code stone} and {@code minecraft:stone} name the same item. */
    static @Nullable Identifier itemId(String text) {
        String trimmed = text.trim();
        if (trimmed.isEmpty() || trimmed.startsWith("#")) {
            return null;
        }
        return Identifier.tryParse(trimmed);
    }

    private static Result item(JsonObject files, String find, String replace) {
        Identifier target = itemId(find);
        Identifier replacement = itemId(replace);
        if (target == null) {
            return Result.error("questlines.editor.find.invalid_item");
        }
        if (replacement == null) {
            return Result.error("questlines.editor.find.invalid_replacement");
        }
        List<Match> matches = new ArrayList<>();
        JsonObject changes = new JsonObject();
        for (Identifier id : documents(files)) {
            JsonObject doc = files.getAsJsonObject(id.toString()).deepCopy();
            int before = matches.size();
            JsonStrings.walk(doc, value -> value.below(NOT_ITEMS) ? null : itemValue(value, id, target, replacement.toString(), matches));
            if (matches.size() > before) {
                changes.add(id.toString(), doc);
            }
        }
        return new Result(matches, changes, null);
    }

    /** The value with {@code target} replaced, where it is the whole value or an {@code {item:...}} token; else null. */
    private static @Nullable String itemValue(JsonStrings.Value value, Identifier document, Identifier target, String replacement,
                                              List<Match> matches) {
        String text = value.text();
        String key = value.key();
        // Objective and reward ids are local names unless written with a namespace; text only has {item:} tokens.
        boolean local = (key.equals("id") && !text.contains(":")) || QuestRefs.TEXT_KEYS.contains(key);
        if (!local && target.equals(itemId(text))) {
            matches.add(new Match(document, value.path(), text, replacement));
            return replacement;
        }
        Matcher matcher = ITEM_TOKEN.matcher(text);
        StringBuilder out = new StringBuilder();
        boolean changed = false;
        while (matcher.find()) {
            boolean same = target.equals(itemId(matcher.group(1)));
            changed |= same;
            matcher.appendReplacement(out, Matcher.quoteReplacement(same ? "{item:" + replacement + "}" : matcher.group()));
        }
        matcher.appendTail(out);
        if (changed) {
            matches.add(new Match(document, value.path(), text, out.toString()));
            return out.toString();
        }
        return null;
    }

    // ------------------------------------------------------------------ quest ids

    private static Result quest(JsonObject files, String find, String replace) {
        Identifier old = Identifier.tryParse(find.trim());
        if (old == null || DraftOps.document(files, old) == null || !DraftOps.isQuest(old)) {
            return Result.error("questlines.editor.find.unknown_quest");
        }
        String raw = replace.trim();
        Identifier renamed = raw.isEmpty() ? null : BookParser.tryResolveReference(old, raw);
        if (renamed == null || !DraftOps.isQuest(renamed)) {
            return Result.error("questlines.editor.find.invalid_replacement");
        }
        if (renamed.equals(old)) {
            return new Result(List.of(), new JsonObject(), null);
        }
        if (files.has(renamed.toString())) {
            return Result.error("questlines.editor.find.taken");
        }
        Identifier from = old;
        Identifier to = renamed;
        List<Match> matches = new ArrayList<>();
        JsonObject changes = new JsonObject();
        matches.add(new Match(old, "", old.toString(), renamed.toString()));
        JsonObject moved = QuestRefs.rewrite(old, renamed, DraftOps.document(files, old), ref -> ref.equals(from) ? to : ref,
                (path, before, after) -> matches.add(new Match(to, path, before, after)));
        JsonArray aliases = moved.has("aliases") && moved.get("aliases").isJsonArray() ? moved.getAsJsonArray("aliases") : new JsonArray();
        if (!aliases.contains(new JsonPrimitive(old.toString()))) {
            aliases.add(old.toString());
        }
        moved.add("aliases", aliases);
        changes.add(old.toString(), JsonNull.INSTANCE);
        changes.add(renamed.toString(), moved);
        for (Identifier id : documents(files)) {
            if (id.equals(old)) {
                continue;
            }
            JsonObject doc = files.getAsJsonObject(id.toString());
            int before = matches.size();
            JsonObject rewritten = QuestRefs.rewrite(id, id, doc, ref -> ref.equals(from) ? to : ref,
                    (path, b, a) -> matches.add(new Match(id, path, b, a)));
            if (matches.size() > before) {
                changes.add(id.toString(), rewritten);
            }
        }
        return new Result(matches, changes, null);
    }
}
