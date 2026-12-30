package com.daqem.questlines.importer.ftb;

import com.daqem.questlines.importer.snbt.Snbt;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

/**
 * The raw files of an FTB Quests book folder ({@code config/ftbquests/quests}): {@code data.snbt},
 * {@code chapter_groups.snbt}, {@code chapters/*.snbt}, {@code reward_tables/*.snbt} and the translations in
 * {@code lang/<code>.snbt} or {@code lang/<code>/**.snbt}. Files that cannot be parsed are listed in {@link #errors}.
 */
final class FtbPack {

    /** A chapter or reward table file: its name without extension, and its content. */
    record File(String name, JsonObject nbt) {
    }

    JsonObject data = new JsonObject();
    final List<JsonObject> groups = new ArrayList<>();
    final List<File> chapters = new ArrayList<>();
    final List<File> tables = new ArrayList<>();
    /** Locale to translation key ({@code quest.<HEX>.title}) to a string or a list of strings. */
    final Map<String, Map<String, JsonElement>> lang = new TreeMap<>();
    final List<String> errors = new ArrayList<>();

    static FtbPack load(Path folder) throws IOException {
        if (!Files.isDirectory(folder)) {
            throw new IOException("No FTB Quests book at " + folder);
        }
        FtbPack pack = new FtbPack();
        Path data = folder.resolve("data.snbt");
        if (Files.isRegularFile(data)) {
            JsonObject parsed = pack.read(data);
            if (parsed != null) {
                pack.data = parsed;
            }
        }
        Path groups = folder.resolve("chapter_groups.snbt");
        if (Files.isRegularFile(groups)) {
            JsonObject parsed = pack.read(groups);
            if (parsed != null) {
                pack.groups.addAll(Nbt.compounds(parsed, "chapter_groups"));
            }
        }
        for (Path file : snbtFiles(folder.resolve("chapters"), false)) {
            JsonObject parsed = pack.read(file);
            if (parsed != null) {
                pack.chapters.add(new File(stem(file), parsed));
            }
        }
        for (Path file : snbtFiles(folder.resolve("reward_tables"), false)) {
            JsonObject parsed = pack.read(file);
            if (parsed != null) {
                pack.tables.add(new File(stem(file), parsed));
            }
        }
        pack.chapters.sort(Comparator.comparingInt((File f) -> Nbt.integer(f.nbt(), "order_index", 0)).thenComparing(File::name));
        pack.tables.sort(Comparator.comparingInt((File f) -> Nbt.integer(f.nbt(), "order_index", 0)).thenComparing(File::name));
        Path lang = folder.resolve("lang");
        if (Files.isDirectory(lang)) {
            try (Stream<Path> entries = Files.list(lang)) {
                for (Path entry : entries.sorted().toList()) {
                    String name = entry.getFileName().toString();
                    if (Files.isDirectory(entry)) {
                        // Newer FTB Quests split each language into a folder of files.
                        for (Path file : snbtFiles(entry, true)) {
                            pack.readLang(name, file);
                        }
                    } else if (name.endsWith(".snbt")) {
                        pack.readLang(stem(entry), entry);
                    }
                }
            }
        }
        return pack;
    }

    private void readLang(String locale, Path file) {
        if (!locale.matches("\\w+")) {
            return;
        }
        JsonObject parsed = read(file);
        if (parsed == null) {
            return;
        }
        Map<String, JsonElement> table = lang.computeIfAbsent(locale.toLowerCase(Locale.ROOT), ignored -> new LinkedHashMap<>());
        parsed.entrySet().forEach(entry -> table.put(normalizeKey(entry.getKey()), entry.getValue()));
    }

    /** {@code quest.1a2b.title} becomes {@code quest.0000000000001A2B.title}, the form object ids are written in. */
    static String normalizeKey(String key) {
        String[] parts = key.split("\\.");
        if (parts.length == 3) {
            String hex = Nbt.hex(parts[1]);
            if (hex != null) {
                return parts[0] + "." + hex + "." + parts[2];
            }
        }
        return key;
    }

    private JsonObject read(Path file) {
        try {
            return Snbt.read(file);
        } catch (IOException | RuntimeException e) {
            errors.add(file.getFileName() + ": " + e.getMessage());
            return null;
        }
    }

    private static List<Path> snbtFiles(Path folder, boolean recursive) throws IOException {
        if (!Files.isDirectory(folder)) {
            return List.of();
        }
        try (Stream<Path> files = recursive ? Files.walk(folder) : Files.list(folder)) {
            return files.filter(path -> Files.isRegularFile(path) && path.getFileName().toString().endsWith(".snbt"))
                    .sorted().toList();
        }
    }

    private static String stem(Path file) {
        String name = file.getFileName().toString();
        return name.substring(0, name.length() - ".snbt".length());
    }
}
