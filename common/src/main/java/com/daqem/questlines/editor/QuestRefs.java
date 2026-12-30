package com.daqem.questlines.editor;

import com.daqem.questlines.book.parse.BookParser;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds and rewrites the quest references inside a document: {@code requires} entries (plain, {@code quest#objective}
 * and object forms), {@code quest} objectives, {@code quest_unlock} rewards (also inside {@code random} and
 * {@code choice} rewards and {@code on_complete}), a questline's {@code focus} and {@code [[quest]]} links in text.
 *
 * <p>References are resolved from the document's old id, mapped, and written back from its new id. A reference whose
 * target did not change and still resolves from the new id keeps the author's spelling.</p>
 */
public final class QuestRefs {

    /** Text keys whose strings may hold {@code [[quest]]} links. */
    public static final Set<String> TEXT_KEYS = Set.of("title", "subtitle", "description", "completion_text", "text",
            "message", "header");
    private static final Pattern LINK = Pattern.compile("\\[\\[([^\\]|]+)((?:\\|[^\\]]+)?)]]");

    /** Receives each rewritten reference: the field path in the document, the old and the new text. */
    @FunctionalInterface
    public interface Report {
        void changed(String path, String before, String after);
    }

    private QuestRefs() {
    }

    /**
     * A copy of {@code doc} with every quest reference mapped. {@code map} returns the new target for a resolved
     * quest id, or the same id to keep it.
     */
    public static JsonObject rewrite(Identifier from, Identifier to, JsonObject doc, Function<Identifier, Identifier> map,
                                     @Nullable Report report) {
        Rewriter rewriter = new Rewriter(from, to, map, report == null ? (p, b, a) -> {
        } : report);
        JsonObject copy = doc.deepCopy();
        rewriter.document(copy);
        return copy;
    }

    /** Whether {@code doc} (with id {@code from}) references {@code target} anywhere. */
    public static boolean references(Identifier from, JsonObject doc, Identifier target) {
        boolean[] found = {false};
        rewrite(from, from, doc, id -> {
            if (id.equals(target)) {
                found[0] = true;
            }
            return id;
        }, null);
        return found[0];
    }

    private static final class Rewriter {
        private final Identifier from;
        private final Identifier to;
        private final Function<Identifier, Identifier> map;
        private final Report report;

        Rewriter(Identifier from, Identifier to, Function<Identifier, Identifier> map, Report report) {
            this.from = from;
            this.to = to;
            this.map = map;
            this.report = report;
        }

        void document(JsonObject doc) {
            JsonElement requires = doc.get("requires");
            if (requires != null) {
                if (requires.isJsonArray()) {
                    JsonArray list = requires.getAsJsonArray();
                    for (int i = 0; i < list.size(); i++) {
                        JsonElement entry = requirement(list.get(i), "requires[" + i + "]");
                        list.set(i, entry);
                    }
                } else {
                    doc.add("requires", requirement(requires, "requires"));
                }
            }
            if (doc.has("focus") && doc.get("focus").isJsonPrimitive()) {
                quest(doc, "focus", "focus");
            }
            list(doc, "objectives");
            list(doc, "rewards");
            list(doc, "on_complete");
            text(doc);
        }

        private void list(JsonObject doc, String key) {
            JsonElement value = doc.get(key);
            if (value == null || !value.isJsonArray()) {
                return;
            }
            JsonArray array = value.getAsJsonArray();
            for (int i = 0; i < array.size(); i++) {
                if (array.get(i).isJsonObject()) {
                    entry(array.get(i).getAsJsonObject(), key + "[" + i + "]");
                }
            }
        }

        private void entry(JsonObject entry, String path) {
            String type = entry.has("type") && entry.get("type").isJsonPrimitive()
                    ? entry.get("type").getAsString().toLowerCase(Locale.ROOT) : "";
            if (type.startsWith("questlines:")) {
                type = type.substring("questlines:".length());
            }
            if ((type.equals("quest") || type.equals("quest_unlock")) && entry.has("quest") && entry.get("quest").isJsonPrimitive()) {
                quest(entry, "quest", path + ".quest");
            }
            if (type.equals("random") || type.equals("choice")) {
                list(entry, "rewards", path);
            }
        }

        private void list(JsonObject owner, String key, String path) {
            JsonElement value = owner.get(key);
            if (value != null && value.isJsonArray()) {
                JsonArray array = value.getAsJsonArray();
                for (int i = 0; i < array.size(); i++) {
                    if (array.get(i).isJsonObject()) {
                        entry(array.get(i).getAsJsonObject(), path + "." + key + "[" + i + "]");
                    }
                }
            }
        }

        private JsonElement requirement(JsonElement entry, String path) {
            if (entry.isJsonPrimitive()) {
                String raw = entry.getAsString();
                String trimmed = raw.trim();
                if (trimmed.startsWith("@") || trimmed.isEmpty()) {
                    return entry;
                }
                int hash = trimmed.indexOf('#');
                String quest = hash >= 0 ? trimmed.substring(0, hash) : trimmed;
                String suffix = hash >= 0 ? trimmed.substring(hash) : "";
                String rewritten = reference(quest);
                if (rewritten == null) {
                    return entry;
                }
                String after = rewritten + suffix;
                if (!after.equals(raw)) {
                    report.changed(path, raw, after);
                }
                return new JsonPrimitive(after);
            }
            if (entry.isJsonObject()) {
                JsonObject object = entry.getAsJsonObject();
                if (object.has("quest") && object.get("quest").isJsonPrimitive()) {
                    quest(object, "quest", path + ".quest");
                } else if (object.has("objective") && object.get("objective").isJsonPrimitive()) {
                    JsonElement rewritten = requirement(object.get("objective"), path + ".objective");
                    object.add("objective", rewritten);
                }
            }
            return entry;
        }

        private void quest(JsonObject owner, String key, String path) {
            String raw = owner.get(key).getAsString();
            String rewritten = reference(raw.trim());
            if (rewritten != null && !rewritten.equals(raw)) {
                report.changed(path, raw, rewritten);
                owner.addProperty(key, rewritten);
            }
        }

        /** The new spelling of a quest reference, or null if it cannot be resolved. */
        private @Nullable String reference(String raw) {
            Identifier target = BookParser.tryResolveReference(from, raw);
            if (target == null) {
                return null;
            }
            Identifier mapped = map.apply(target);
            if (mapped == null) {
                mapped = target;
            }
            // The old spelling is kept when it still means the same quest from the new place.
            if (mapped.equals(target) && target.equals(BookParser.tryResolveReference(to, raw))) {
                return raw;
            }
            return DraftOps.reference(to, mapped);
        }

        /** Links in text values: strings written under a text key, also inside lists. */
        private void text(JsonObject doc) {
            JsonStrings.walk(doc, value -> {
                if (!TEXT_KEYS.contains(value.key())) {
                    return null;
                }
                String after = rewriteLinks(value.text());
                if (after.equals(value.text())) {
                    return null;
                }
                report.changed(value.path(), value.text(), after);
                return after;
            });
        }

        private String rewriteLinks(String text) {
            Matcher matcher = LINK.matcher(text);
            StringBuilder out = new StringBuilder();
            while (matcher.find()) {
                String rewritten = reference(matcher.group(1).trim());
                String replacement = rewritten == null ? matcher.group() : "[[" + rewritten + matcher.group(2) + "]]";
                matcher.appendReplacement(out, Matcher.quoteReplacement(replacement));
            }
            matcher.appendTail(out);
            return out.toString();
        }
    }
}
