package com.daqem.questlines.book.files;

import com.daqem.questlines.book.BookProblem;
import com.daqem.questlines.book.BookTranslations;
import com.daqem.yamlconfig.api.yaml.YamlDocumentException;
import com.google.gson.*;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static java.nio.file.StandardCopyOption.*;

/** A reload snapshot including the exact override bytes (UTF-8) used for conflict checks and backups. */
public final class BookFiles {
    private final Path root;
    private final Map<String, String> disk = new TreeMap<>();
    private final Map<Identifier, String> paths = new HashMap<>();
    /** Ids that exist below the config overrides, in data packs or global packs. */
    private final Set<Identifier> packed = new HashSet<>();
    public final Map<Identifier, JsonObject> documents = new LinkedHashMap<>();
    public final Map<Identifier, String> origins = new HashMap<>();
    public final List<BookProblem> errors = new ArrayList<>();
    /** Book lang files ({@code <ns>/lang/<code>.json}), merged per language; later layers win. */
    public final Map<String, Map<String, String>> lang = new TreeMap<>();
    /** The files each document was read from, lowest layer first, for problem locations. */
    private final Map<Identifier, List<Source>> sources = new HashMap<>();

    /** One file that contributed to a document. {@code file} is the name shown to packmakers. */
    private static final class Source {
        final String file;
        final boolean patch;
        private String text;
        private SourceLines lines;

        Source(String file, String text, boolean patch) {
            this.file = file;
            this.text = text;
            this.patch = patch;
        }

        String file() {
            return file;
        }

        boolean patch() {
            return patch;
        }

        /** Scanned on first use: most loads have no problems at all. */
        SourceLines lines() {
            if (lines == null) {
                lines = SourceLines.of(file, text);
                text = null;
            }
            return lines;
        }
    }

    public BookFiles(Path root) {
        this.root = root;
    }

    /** Reads the book documents and lang files of every pack in {@code manager}, lowest pack first. */
    public void readPacks(ResourceManager manager) {
        // Knot registers global packs in this same repository. Keep lower layers for patches.
        manager.listResourceStacks("questlines", id -> supported(id.getPath())).forEach((file, stack) -> {
            String name = file.getPath().substring("questlines/".length());
            Identifier id = Identifier.fromNamespaceAndPath(file.getNamespace(), stem(name));
            String language = BookTranslations.languageOf(name);
            for (var resource : stack) {
                String shown = resource.sourcePackId() + "/data/" + file.getNamespace() + "/" + file.getPath();
                try (var input = resource.open()) {
                    String text = new String(input.readAllBytes(), StandardCharsets.UTF_8);
                    JsonObject layer = BookFormat.read(file.toString(), text);
                    if (language != null) {
                        mergeLang(language, layer);
                        continue;
                    }
                    merge(id, layer, resource.sourcePackId());
                    recordSource(id, shown, text, layer);
                } catch (Exception e) {
                    errors.add(readError(id, shown, e));
                }
            }
        });
    }

    private static boolean supported(String name) {
        return BookFormat.supported(name);
    }

    private static String stem(String path) {
        return BookFormat.stem(path);
    }

    private Map<String, String> snapshot() throws IOException {
        Map<String, String> contents = new TreeMap<>();
        Files.createDirectories(root);
        try (var files = Files.walk(root)) {
            for (Path path : files.filter(p -> Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS)
                    && supported(p.toString())).toList()) {
                contents.put(root.relativize(path).toString().replace('\\', '/'), Files.readString(path));
            }
        }
        return contents;
    }

    /** Reads the override folder on top of the packs and keeps its exact contents for later writes. */
    public void readOverrides() throws IOException {
        disk.putAll(snapshot());
        disk.forEach((name, source) -> {
            int slash = name.indexOf('/');
            if (slash < 1) return;
            Identifier id = Identifier.tryBuild(name.substring(0, slash), stem(name.substring(slash + 1)));
            if (id == null) {
                errors.add(new BookProblem(Identifier.parse("questlines:book"), true, "Invalid path " + name));
                return;
            }
            String shown = "config/questlines/book/" + name;
            String language = BookTranslations.languageOf(name.substring(slash + 1));
            if (language != null) {
                try {
                    mergeLang(language, BookFormat.read(name, source));
                } catch (Exception e) {
                    errors.add(readError(id, shown, e));
                }
                return;
            }
            try {
                paths.put(id, name);
                JsonObject layer = BookFormat.read(name, source);
                applyLayer(id, layer, name);
                recordSource(id, shown, source, layer);
            } catch (Exception e) {
                errors.add(readError(id, shown, e));
            }
        });
    }

    private void mergeLang(String language, JsonObject layer) {
        BookTranslations.flatten(layer, "", lang.computeIfAbsent(language, ignored -> new TreeMap<>()));
    }

    private void recordSource(Identifier id, String file, String text, JsonObject layer) {
        if (layer.has("disabled") && layer.get("disabled").getAsBoolean()) {
            sources.remove(id);
            return;
        }
        List<Source> layers = sources.computeIfAbsent(id, ignored -> new ArrayList<>());
        boolean patch = layer.has("patch");
        if (!patch) {
            layers.clear();
        }
        layers.add(new Source(file, text, patch));
    }

    /** A file that could not be read: syntax errors carry their line, from YamlConfig or Gson. */
    static BookProblem readError(Identifier id, String file, Exception e) {
        int line = 0;
        String field = null;
        for (Throwable cause = e; cause != null; cause = cause.getCause()) {
            if (cause instanceof YamlDocumentException yaml) {
                line = yaml.mark().line();
                String mark = yaml.mark().field();
                field = mark.startsWith("$.") ? mark.substring(2) : null;
                break;
            }
            Matcher json = JSON_POSITION.matcher(String.valueOf(cause.getMessage()));
            if (json.find()) {
                line = Integer.parseInt(json.group(1));
                field = json.group(2).isEmpty() ? null : json.group(2);
                break;
            }
        }
        return new BookProblem(id, true, "Cannot read file: " + e.getMessage(), id, field, file, line);
    }

    private static final Pattern JSON_POSITION =
            Pattern.compile("line (\\d+) column \\d+ path \\$\\.?(\\S*)");

    /** Fills in the file and line of a problem in a live document. */
    public BookProblem locate(BookProblem problem) {
        return locate(problem, null);
    }

    /**
     * Fills in the file and line of a problem. With a {@code draft}, documents the draft changed only get their file,
     * since their lines on disk no longer match.
     */
    public BookProblem locate(BookProblem problem, @Nullable Map<Identifier, JsonObject> draft) {
        if (problem.file() != null || problem.document() == null) {
            return problem;
        }
        List<Source> layers = sources.get(problem.document());
        if (layers == null || layers.isEmpty()) {
            return problem;
        }
        Source top = layers.getLast();
        if (draft != null && !Objects.equals(draft.get(problem.document()), documents.get(problem.document()))) {
            return problem.located(top.file(), 0);
        }
        String field = problem.field();
        if (field == null) {
            return problem.located(top.file(), 0);
        }
        for (int i = layers.size() - 1; i >= 0; i--) {
            Source layer = layers.get(i);
            if (layer.patch() ? layer.lines().has("patch." + field) : layer.lines().has(field)) {
                return problem.located(layer.file(), layer.lines().line(layer.patch() ? "patch." + field : field));
            }
        }
        Source base = layers.getFirst();
        return base.patch() ? problem.located(top.file(), 0) : problem.located(base.file(), base.lines().line(field));
    }

    /** Adds a pack layer (data pack, mod or global pack) on top of earlier ones. */
    public void merge(Identifier id, JsonObject layer, String origin) {
        packed.add(id);
        applyLayer(id, layer, origin);
    }

    private void applyLayer(Identifier id, JsonObject layer, String origin) {
        if (layer.has("disabled") && layer.get("disabled").getAsBoolean()) {
            documents.remove(id);
        } else if (layer.has("patch")) {
            JsonObject target = documents.getOrDefault(id, new JsonObject()).deepCopy();
            patch(target, layer.getAsJsonObject("patch"));
            documents.put(id, target);
        } else documents.put(id, layer);
        origins.put(id, origin);
    }

    private static void patch(JsonObject target, JsonObject patch) {
        patch.entrySet().forEach(entry -> {
            String key = entry.getKey();
            JsonElement value = entry.getValue();
            if (value.isJsonNull()) target.remove(key);
            else if (value.isJsonObject()) {
                JsonObject nested = target.has(key) && target.get(key).isJsonObject() ? target.getAsJsonObject(key) : new JsonObject();
                patch(nested, value.getAsJsonObject());
                target.add(key, nested);
            } else target.add(key, value.deepCopy());
        });
    }

    private Path safe(String name) throws IOException {
        if (!supported(name) || name.contains("\\") || name.contains(":")) throw invalidName(name);
        Path path = root;
        for (String part : name.split("/", -1)) {
            if (part.isBlank() || part.equals(".") || part.equals("..")) throw invalidName(name);
            path = path.resolve(part);
            if (Files.isSymbolicLink(path)) throw symbolicLink(path);
        }
        return path;
    }

    private static BookFilesException invalidName(String name) {
        return new BookFilesException("questlines.editor.error.invalid_file", "Invalid book file name %s", name);
    }

    /** Files are never written through a link, which could point outside the config folder. */
    public static BookFilesException symbolicLink(Path path) {
        return new BookFilesException("questlines.editor.error.symbolic_link", "Not writing through the symbolic link %s",
                path.toString());
    }

    public String publish(Map<Identifier, JsonObject> draft) throws IOException {
        return publish(draft, Map.of(), null);
    }

    /**
     * Publishes a draft together with raw override files (such as book lang files; a null value deletes) in one
     * backup. New documents get {@code newExtension} when given, otherwise the format of their folder.
     */
    public String publish(Map<Identifier, JsonObject> draft, Map<String, String> files,
                          @Nullable String newExtension) throws IOException {
        if (!errors.isEmpty()) {
            throw new BookFilesException("questlines.editor.error.unreadable", "The book has unreadable files: %s",
                    errors.getFirst().toString());
        }
        JsonObject writes = new JsonObject();
        files.forEach((name, text) -> {
            if (text == null) {
                if (disk.containsKey(name)) writes.add(name, JsonNull.INSTANCE);
            } else if (!text.equals(disk.get(name))) {
                writes.addProperty(name, text);
            }
        });
        Set<Identifier> ids = new LinkedHashSet<>(documents.keySet());
        ids.addAll(draft.keySet());
        for (Identifier id : ids) {
            JsonObject value = draft.get(id);
            if (Objects.equals(value, documents.get(id))) continue;
            String name = paths.getOrDefault(id, id.getNamespace() + "/" + id.getPath()
                    + (newExtension != null ? newExtension : extensionFor(id)));
            if (value != null) {
                writes.addProperty(name, BookFormat.write(name, disk.get(name), value));
            } else if (packed.contains(id)) {
                // A pack still provides the document; an override hides it.
                writes.addProperty(name, "{\"disabled\":true}\n");
            } else {
                writes.add(name, JsonNull.INSTANCE);
            }
        }
        return commit(writes);
    }

    /** New files follow the format already used in their folder, JSON by default. */
    private String extensionFor(Identifier id) {
        String folder = id.getNamespace() + "/" + (id.getPath().contains("/") ? id.getPath().substring(0, id.getPath().lastIndexOf('/') + 1) : "");
        long yaml = disk.keySet().stream().filter(n -> n.startsWith(folder) && n.indexOf('/', folder.length()) < 0 && BookFormat.isYaml(n)).count();
        long json = disk.keySet().stream().filter(n -> n.startsWith(folder) && n.indexOf('/', folder.length()) < 0 && BookFormat.isJson(n)).count();
        return yaml > json ? ".yaml" : ".json";
    }

    private Path backups() {
        return root.resolveSibling("backups");
    }

    public List<String> list() throws IOException {
        Files.createDirectories(backups());
        try (var paths = Files.list(backups())) {
            return paths.map(p -> p.getFileName().toString()).filter(n -> n.matches("[0-9]+-[a-f0-9-]+"))
                    .sorted(Comparator.reverseOrder()).toList();
        }
    }

    public String restore(String id) throws IOException {
        if (!list().contains(id)) {
            throw new BookFilesException("questlines.command.backup.unknown", "Unknown backup %s", id);
        }
        return commit(JsonParser.parseString(Files.readString(backups().resolve(id))).getAsJsonObject());
    }

    private String commit(JsonObject writes) throws IOException {
        if (!disk.equals(snapshot())) {
            throw new BookFilesException("questlines.editor.error.changed_on_disk", "Book files changed on disk. Reload before editing.");
        }
        JsonObject backup = new JsonObject();
        for (String name : writes.keySet()) {
            safe(name);
            String before = disk.get(name);
            if (before == null) {
                backup.add(name, JsonNull.INSTANCE);
            } else {
                backup.addProperty(name, before);
            }
        }
        String id = System.currentTimeMillis() + "-" + UUID.randomUUID();
        Files.createDirectories(backups());
        Files.writeString(backups().resolve(id), backup.toString(), StandardOpenOption.CREATE_NEW);
        try {
            write(writes);
        } catch (IOException failure) {
            try { write(backup); } catch (IOException rollback) { failure.addSuppressed(rollback); }
            throw failure;
        }
        return id;
    }

    private void write(JsonObject writes) throws IOException {
        for (var entry : writes.entrySet()) {
            Path path = safe(entry.getKey());
            if (entry.getValue().isJsonNull()) Files.deleteIfExists(path);
            else {
                Files.createDirectories(path.getParent());
                Path temp = Files.createTempFile(path.getParent(), ".quest-", ".tmp");
                try {
                    Files.writeString(temp, entry.getValue().getAsString());
                    Files.move(temp, path, ATOMIC_MOVE, REPLACE_EXISTING);
                } finally {
                    Files.deleteIfExists(temp);
                }
            }
        }
    }
}
