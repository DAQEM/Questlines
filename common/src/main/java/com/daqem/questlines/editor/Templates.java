package com.daqem.questlines.editor;

import com.daqem.questlines.Questlines;
import com.daqem.questlines.book.files.BookFiles;
import com.daqem.questlines.book.files.BookFilesException;
import com.daqem.questlines.book.files.BookFormat;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Quest templates: a selection saved as a reusable group of quests, stored as YAML in
 * {@code config/questlines/templates/<name>.yaml}:
 * <pre>
 * title: Tiered machine
 * description: One quest per machine tier
 * quests:
 *   machine_t1:
 *     title: Basic machine
 *     position: [0, 0]
 *   machine_t2:
 *     requires: machine_t1
 *     position: [2, 0]
 * </pre>
 * Quests are keyed by a local name. References between them use that name; references to quests outside the template
 * are full ids. Inserting gives every quest a fresh id in the target questline and points references at the copies.
 */
public final class Templates {

    /** Template quests live in this virtual folder while their references are rewritten. */
    private static final String NAMESPACE = "questlines_template";
    private static final Pattern NAME = Pattern.compile("[a-z0-9_.-]{1,64}");

    private Templates() {
    }

    private static Identifier local(String name) {
        return Identifier.fromNamespaceAndPath(NAMESPACE, "t/" + name);
    }

    /** Whether a template name is a valid file name. */
    public static boolean validName(String name) {
        return NAME.matcher(name).matches();
    }

    /**
     * A template document from quests of a draft. Positions become relative to the top-left quest; aliases are
     * dropped since they belong to the original quests.
     */
    public static JsonObject create(JsonObject files, Collection<Identifier> ids, String title, String description) {
        Map<Identifier, String> names = new LinkedHashMap<>();
        Set<String> used = new HashSet<>();
        for (Identifier id : ids) {
            if (DraftOps.document(files, id) == null || !DraftOps.isQuest(id)) {
                continue;
            }
            String base = DraftOps.slug(id.getPath().substring(id.getPath().lastIndexOf('/') + 1));
            String name = base;
            for (int i = 2; !used.add(name); i++) {
                name = base + "_" + i;
            }
            names.put(id, name);
        }
        double minX = Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        for (Identifier id : names.keySet()) {
            float[] p = DraftOps.position(DraftOps.document(files, id));
            minX = Math.min(minX, p[0]);
            minY = Math.min(minY, p[1]);
        }
        JsonObject quests = new JsonObject();
        for (var entry : names.entrySet()) {
            Identifier id = entry.getKey();
            Identifier target = local(entry.getValue());
            JsonObject doc = QuestRefs.rewrite(id, target, DraftOps.document(files, id),
                    ref -> names.containsKey(ref) ? local(names.get(ref)) : ref, null);
            doc.remove("aliases");
            float[] p = DraftOps.position(doc);
            quests.add(entry.getValue(), DraftOps.withPosition(doc, p[0] - minX, p[1] - minY));
        }
        JsonObject template = new JsonObject();
        if (!title.isBlank()) {
            template.addProperty("title", title);
        }
        if (!description.isBlank()) {
            template.addProperty("description", description);
        }
        template.add("quests", quests);
        return template;
    }

    /** The quests of a template, keyed by local name. Entries that are not objects are skipped. */
    public static Map<String, JsonObject> quests(JsonObject template) {
        Map<String, JsonObject> result = new LinkedHashMap<>();
        JsonElement quests = template.get("quests");
        if (quests != null && quests.isJsonObject()) {
            for (var entry : quests.getAsJsonObject().entrySet()) {
                if (entry.getValue().isJsonObject() && validName(entry.getKey())) {
                    result.put(entry.getKey(), entry.getValue().getAsJsonObject());
                }
            }
        }
        return result;
    }

    /**
     * Changes that insert a template into a questline with its top-left quest at {@code (x, y)}. Every quest gets a
     * fresh id; references between template quests point to the new ids, other references stay as written.
     */
    public static JsonObject insert(JsonObject template, JsonObject files, Identifier questline, double x, double y) {
        Map<String, JsonObject> quests = quests(template);
        Map<Identifier, Identifier> fresh = new HashMap<>();
        Set<Identifier> taken = new HashSet<>();
        for (String name : quests.keySet()) {
            Identifier id = DraftOps.freeId(files, questline, name, taken);
            taken.add(id);
            fresh.put(local(name), id);
        }
        double minX = Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        for (JsonObject doc : quests.values()) {
            float[] p = DraftOps.position(doc);
            minX = Math.min(minX, p[0]);
            minY = Math.min(minY, p[1]);
        }
        JsonObject changes = new JsonObject();
        for (var entry : quests.entrySet()) {
            Identifier from = local(entry.getKey());
            Identifier to = fresh.get(from);
            JsonObject doc = QuestRefs.rewrite(from, to, entry.getValue(), ref -> fresh.getOrDefault(ref, ref), null);
            doc.remove("aliases");
            float[] p = DraftOps.position(doc);
            changes.add(to.toString(), DraftOps.withPosition(doc, x + p[0] - minX, y + p[1] - minY));
        }
        return changes;
    }

    // ------------------------------------------------------------------ storage

    /** {@code config/questlines/templates}, next to the book overrides. */
    public static Path directory(Path bookDirectory) {
        return bookDirectory.resolveSibling("templates");
    }

    /** Every readable template in a folder, sorted by name, with its file name (without extension) as {@code name}. */
    public static List<JsonObject> list(Path directory) throws IOException {
        List<JsonObject> result = new ArrayList<>();
        if (!Files.isDirectory(directory)) {
            return result;
        }
        try (var paths = Files.list(directory)) {
            for (Path path : paths.sorted().toList()) {
                String file = path.getFileName().toString();
                if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) || !BookFormat.supported(file)
                        || !validName(BookFormat.stem(file))) {
                    continue;
                }
                try {
                    JsonObject template = BookFormat.read(file, Files.readString(path));
                    template.addProperty("name", BookFormat.stem(file));
                    result.add(template);
                } catch (RuntimeException e) {
                    Questlines.API.LOGGER.warn("Cannot read quest template {}: {}", path, e.getMessage());
                }
            }
        }
        return result;
    }

    /** Writes a template as YAML, replacing an existing one with the same name. Returns the file. */
    public static Path save(Path directory, String name, JsonObject template) throws IOException {
        if (!validName(name)) {
            throw new BookFilesException("questlines.editor.error.template_name", "Invalid template name %s", name);
        }
        JsonObject copy = template.deepCopy();
        copy.remove("name");
        Files.createDirectories(directory);
        Path file = directory.resolve(name + ".yaml");
        if (Files.isSymbolicLink(file)) {
            throw BookFiles.symbolicLink(file);
        }
        Path json = directory.resolve(name + ".json");
        Files.deleteIfExists(json);
        Files.writeString(file, BookFormat.yaml(copy));
        return file;
    }

    /** Deletes a template; returns whether a file was removed. */
    public static boolean delete(Path directory, String name) throws IOException {
        if (!validName(name)) {
            return false;
        }
        boolean removed = false;
        for (String extension : List.of(".yaml", ".yml", ".json")) {
            removed |= Files.deleteIfExists(directory.resolve(name + extension));
        }
        return removed;
    }

    /** A template name from a title. */
    public static String nameOf(@Nullable String title) {
        String slug = title == null ? "" : title.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_.-]+", "_").replaceAll("^_+|_+$", "");
        if (slug.length() > 64) {
            slug = slug.substring(0, 64);
        }
        return slug.isEmpty() ? "template" : slug;
    }
}
