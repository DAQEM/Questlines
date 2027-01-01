package com.daqem.questlines.importer;

import com.daqem.questlines.Questlines;
import com.daqem.questlines.book.BookLoader;
import com.daqem.questlines.book.BookProblem;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.parse.BookParser;
import com.daqem.questlines.book.files.BookFilesException;
import com.daqem.questlines.book.files.BookFormat;
import com.daqem.questlines.editor.EditorServer;
import com.daqem.questlines.engine.QuestEngine;
import com.daqem.questlines.progress.PlayerQuestData;
import com.daqem.questlines.progress.ProgressStorage;
import com.daqem.questlines.progress.QuestProgress;
import com.daqem.questlines.progress.SharedProgress;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Runs {@link BookImporter}s for {@code /questlines import}: converts, checks every piece against the running game,
 * publishes through the editor's publish path (validation, one backup, reload) and writes the id map and report to
 * {@code config/questlines/import/}. Progress imports apply to online players right away and to everyone else when they
 * next join. Server thread only.
 */
public final class ImportService {

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final String CHECK_NAMESPACE = "questlines_import_check";

    private ImportService() {
    }

    /** {@code config/questlines/import/}: id maps and reports. */
    public static Path folder() {
        return BookLoader.configDirectory().resolveSibling("import");
    }

    private static Component text(String key, String fallback, Object... args) {
        return Component.translatableWithFallback(Questlines.MOD_ID + ".command.import." + key, fallback, args);
    }

    private static Path resolve(MinecraftServer server, @Nullable String path, Path fallback) {
        if (path == null || path.isBlank()) {
            return fallback;
        }
        Path given = Path.of(path.trim());
        return given.isAbsolute() ? given : server.getServerDirectory().resolve(given).normalize();
    }

    private static String shown(MinecraftServer server, Path path) {
        Path base = server.getServerDirectory().toAbsolutePath().normalize();
        Path absolute = path.toAbsolutePath().normalize();
        return (absolute.startsWith(base) ? base.relativize(absolute) : absolute).toString().replace('\\', '/');
    }

    // ------------------------------------------------------------------ book

    /** {@code /questlines import <importer> [--dry-run] [path]}. */
    public static int importBook(CommandSourceStack source, String importerId, @Nullable String path, boolean dryRun) {
        MinecraftServer server = source.getServer();
        BookImporter importer = BookImporters.get(importerId);
        if (importer == null) {
            source.sendFailure(text("unknown", "Unknown importer %s; available: %s", importerId,
                    String.join(", ", BookImporters.all().stream().map(BookImporter::id).toList())));
            return 0;
        }
        String namespace = importer.defaultNamespace();
        Path from = resolve(server, path, importer.defaultSource(server));
        try {
            Path idFile = ImportIdMap.file(folder(), importer.id(), namespace);
            ImportIdMap previous = ImportIdMap.load(idFile);
            ImportResult result = importer.convert(from, new ImportOptions(namespace, new GameValidator(server.registryAccess()), previous));
            ImportReport report = result.report();
            report.note("Source: " + shown(server, from));
            if (dryRun) {
                report.note("Dry run: nothing was written to the book.");
            }

            EditorServer.ImportPublish published = EditorServer.publishImport(server, namespace,
                    replacedDocuments(previous, namespace), result.documents(), langFiles(previous, result, namespace), dryRun);
            Path reportFile = folder().resolve(importer.id() + "-" + namespace + (dryRun ? "-dry-run" : "") + "-report.md");
            if (!published.problems().isEmpty()) {
                published.problems().forEach(problem -> unmapped(report, problem));
                report.note("The import was not written: the converted book has " + published.problems().size() + " error(s).");
                String reportPath = writeReport(server, reportFile, report);
                source.sendFailure(text("blocked", "Import of %s not written: %s book error(s), first: %s. Report: %s",
                        importer.displayName(), published.problems().size(), published.problems().getFirst().message(), reportPath));
                return 0;
            }
            if (published.backup() != null) {
                report.note("Written to config/questlines/book/" + namespace + "/ (backup " + published.backup() + ").");
                result.ids().save(idFile);
            }
            String reportPath = writeReport(server, reportFile, report);
            Component message = dryRun
                    ? text("dry_run", "Dry run of %s import into %s: %s; %s not imported, %s approximated. Report: %s",
                    importer.displayName(), namespace, report.countsLine(), report.count(ImportReport.Severity.UNMAPPED),
                    report.count(ImportReport.Severity.APPROXIMATED), reportPath)
                    : text("done", "Imported %s into %s: %s; %s not imported, %s approximated. Report: %s",
                    importer.displayName(), namespace, report.countsLine(), report.count(ImportReport.Severity.UNMAPPED),
                    report.count(ImportReport.Severity.APPROXIMATED), reportPath);
            source.sendSuccess(() -> message, !dryRun);
            return Math.max(1, report.count("quests"));
        } catch (Exception e) {
            return failed(source, "Import", from, e);
        }
    }

    /** The documents of an earlier import into {@code namespace}: gone ones are removed, the rest replaced. */
    static List<Identifier> replacedDocuments(@Nullable ImportIdMap previous, String namespace) {
        if (previous == null) {
            return List.of();
        }
        List<Identifier> replaced = new ArrayList<>();
        for (String id : previous.documents) {
            Identifier parsed = Identifier.tryParse(id);
            if (parsed != null && parsed.getNamespace().equals(namespace)) {
                replaced.add(parsed);
            }
        }
        return replaced;
    }

    /**
     * The lang files to write, by path below the book folder, as YAML: the earlier import's files map to null
     * (deleted) unless the new import writes them again. Records the new names in the result's id map.
     */
    static Map<String, String> langFiles(@Nullable ImportIdMap previous, ImportResult result, String namespace) {
        Map<String, String> files = new LinkedHashMap<>();
        if (previous != null) {
            previous.files.forEach(name -> files.put(name, null));
        }
        result.lang().forEach((code, entries) -> {
            JsonObject lang = new JsonObject();
            entries.forEach(lang::addProperty);
            String name = namespace + "/lang/" + code + ".yaml";
            files.put(name, BookFormat.yaml(lang));
            result.ids().files.add(name);
        });
        return files;
    }

    /** Lists a book error of the converted book in the report. */
    private static void unmapped(ImportReport report, BookProblem problem) {
        String where = problem.file() == null ? "" : " (" + problem.file() + (problem.line() > 0 ? ":" + problem.line() : "") + ")";
        report.unmapped(problem.source().toString(), problem.document() == null ? "" : problem.document().toString(),
                "book problem", problem.message() + where);
    }

    /** Writes the report; returns its path as shown to the player. */
    private static String writeReport(MinecraftServer server, Path file, ImportReport report) throws IOException {
        write(file, report.render());
        return shown(server, file);
    }

    /**
     * Reports a failed import. A refused write (the book is reloading, files changed on disk) is expected and only
     * shown; anything else is also logged.
     */
    private static int failed(CommandSourceStack source, String what, Path from, Exception e) {
        if (e instanceof BookFilesException refused) {
            source.sendFailure(text("failed", "Import failed: %s", refused.text()));
        } else {
            Questlines.API.LOGGER.warn("{} from {} failed", what, from, e);
            source.sendFailure(text("failed", "Import failed: %s", String.valueOf(e.getMessage())));
        }
        return 0;
    }

    // -------------------------------------------------------------- progress

    /** {@code /questlines import <importer> progress [path]}. */
    public static int importProgress(CommandSourceStack source, String importerId, @Nullable String path) {
        MinecraftServer server = source.getServer();
        BookImporter importer = BookImporters.get(importerId);
        if (importer == null || !importer.supportsProgress()) {
            source.sendFailure(text("no_progress", "Importer %s cannot import progress", importerId));
            return 0;
        }
        String namespace = importer.defaultNamespace();
        Path from = resolve(server, path, importer.defaultProgressSource(server));
        try {
            ImportIdMap ids = ImportIdMap.load(ImportIdMap.file(folder(), importer.id(), namespace));
            if (ids == null) {
                source.sendFailure(text("no_book", "Import the %s book first: /questlines import %s",
                        importer.displayName(), importer.id()));
                return 0;
            }
            ProgressImport progress = importer.convertProgress(from, ids);
            ImportReport report = progress.report();
            report.note("Source: " + shown(server, from));
            int online = 0;
            Map<UUID, Map<Identifier, ProgressImport.QuestRecord>> later = new LinkedHashMap<>();
            for (Map.Entry<UUID, Map<Identifier, ProgressImport.QuestRecord>> player : progress.players().entrySet()) {
                ServerPlayer onlinePlayer = server.getPlayerList().getPlayer(player.getKey());
                if (onlinePlayer != null) {
                    apply(onlinePlayer, player.getValue());
                    online++;
                } else {
                    later.put(player.getKey(), player.getValue());
                }
            }
            if (!later.isEmpty()) {
                savePending(server, later);
            }
            if (online > 0) {
                for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                    QuestEngine.refresh(player);
                }
            }
            report.note(online + " online player(s) updated now; " + later.size() + " player(s) get their progress when they next join.");
            String reportPath = writeReport(server, folder().resolve(importer.id() + "-" + namespace + "-progress-report.md"), report);
            int players = progress.players().size();
            Component message = text("progress_done", "Imported %s progress of %s player(s): %s now, %s on their next join. Report: %s",
                    importer.displayName(), players, online, later.size(), reportPath);
            source.sendSuccess(() -> message, true);
            return Math.max(1, players);
        } catch (Exception e) {
            return failed(source, "Progress import", from, e);
        }
    }

    /**
     * Merges imported progress into a player's data, keeping whatever is further along. Shared quests go to the
     * player's team holder. Does not fire quest events or grant rewards; the caller refreshes the player.
     */
    static void apply(ServerPlayer player, Map<Identifier, ProgressImport.QuestRecord> quests) {
        QuestBook book = QuestBook.get();
        PlayerQuestData data = QuestEngine.data(player);
        quests.forEach((quest, record) -> {
            if (book.quest(quest) != null) {
                merge(data.getOrCreate(quest), record);
            }
        });
        ProgressStorage.saved(player, data);
        SharedProgress.markDirty(player.level().getServer());
    }

    /**
     * Merges one imported quest into its progress, never moving it back: objective counts and completions only rise,
     * the completion time is set only on a quest that is not completed yet, and the claim only counts on a completed
     * quest.
     */
    static void merge(QuestProgress progress, ProgressImport.QuestRecord record) {
        record.counts().forEach((objective, count) -> {
            if (count > progress.count(objective)) {
                progress.setCount(objective, count);
            }
        });
        if (record.completedAt() > 0 && !progress.isCompleted()) {
            progress.setCompletedAt(record.completedAt());
        }
        if (record.completions() > progress.completions()) {
            progress.setCompletions(record.completions());
        }
        if (record.claimed() && progress.isCompleted()) {
            progress.setClaimed(true);
        }
    }

    private static Path pendingFile(MinecraftServer server) {
        return server.getWorldPath(LevelResource.DATA).resolve(Questlines.MOD_ID).resolve("import_pending.json");
    }

    private static void savePending(MinecraftServer server, Map<UUID, Map<Identifier, ProgressImport.QuestRecord>> players) throws IOException {
        Path file = pendingFile(server);
        JsonObject json = Files.isRegularFile(file) ? JsonParser.parseString(Files.readString(file)).getAsJsonObject() : new JsonObject();
        players.forEach((uuid, quests) -> {
            JsonObject player = json.has(uuid.toString()) ? json.getAsJsonObject(uuid.toString()) : new JsonObject();
            quests.forEach((quest, record) -> {
                JsonObject entry = new JsonObject();
                JsonObject counts = new JsonObject();
                record.counts().forEach(counts::addProperty);
                entry.add("counts", counts);
                entry.addProperty("completed_at", record.completedAt());
                entry.addProperty("completions", record.completions());
                entry.addProperty("claimed", record.claimed());
                player.add(quest.toString(), entry);
            });
            json.add(uuid.toString(), player);
        });
        write(file, GSON.toJson(json));
    }

    /** Applies progress imported while the player was offline; called when a player joins, before the refresh. */
    public static void joined(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        Path file = pendingFile(server);
        if (!Files.isRegularFile(file)) {
            return;
        }
        try {
            JsonObject json = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            JsonElement mine = json.remove(player.getUUID().toString());
            if (mine == null || !mine.isJsonObject()) {
                return;
            }
            Map<Identifier, ProgressImport.QuestRecord> quests = new LinkedHashMap<>();
            for (Map.Entry<String, JsonElement> entry : mine.getAsJsonObject().entrySet()) {
                Identifier quest = Identifier.tryParse(entry.getKey());
                if (quest == null || !entry.getValue().isJsonObject()) {
                    continue;
                }
                JsonObject record = entry.getValue().getAsJsonObject();
                Map<String, Integer> counts = new LinkedHashMap<>();
                record.getAsJsonObject("counts").entrySet().forEach(count -> counts.put(count.getKey(), count.getValue().getAsInt()));
                quests.put(quest, new ProgressImport.QuestRecord(counts, record.get("completed_at").getAsLong(),
                        record.get("completions").getAsInt(), record.get("claimed").getAsBoolean()));
            }
            apply(player, quests);
            if (json.isEmpty()) {
                Files.deleteIfExists(file);
            } else {
                write(file, GSON.toJson(json));
            }
            Questlines.API.LOGGER.info("Applied imported quest progress to {}", player.getScoreboardName());
        } catch (Exception e) {
            Questlines.API.LOGGER.warn("Could not apply imported quest progress to {}", player.getScoreboardName(), e);
        }
    }

    private static void write(Path file, String text) throws IOException {
        Files.createDirectories(file.getParent());
        Path temp = Files.createTempFile(file.getParent(), ".import-", ".tmp");
        try {
            Files.writeString(temp, text, StandardCharsets.UTF_8);
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    // ------------------------------------------------------------- validator

    /**
     * Checks pieces by loading them as part of a one-quest book with the server's registries, so an unknown item or
     * entity is caught per objective or reward instead of failing the whole import.
     */
    static final class GameValidator implements ImportValidator {

        private static final Identifier QUEST = Identifier.fromNamespaceAndPath(CHECK_NAMESPACE, "check/quest");
        private final HolderLookup.Provider registries;

        GameValidator(HolderLookup.Provider registries) {
            this.registries = registries;
        }

        private @Nullable String check(String key, JsonElement value) {
            JsonObject quest = new JsonObject();
            if (key.equals("objectives") || key.equals("rewards")) {
                JsonArray list = new JsonArray();
                list.add(value.deepCopy());
                quest.add(key, list);
            } else {
                quest.add(key, value.deepCopy());
            }
            try {
                BookParser parser = new BookParser(registries.createSerializationContext(JsonOps.INSTANCE));
                QuestBook book = parser.parse(Map.of(QUEST, quest));
                Set<String> errors = new LinkedHashSet<>();
                for (BookProblem problem : book.problems()) {
                    if (problem.error()) {
                        errors.add(problem.message());
                    }
                }
                return errors.isEmpty() ? null : String.join("; ", errors);
            } catch (RuntimeException e) {
                return String.valueOf(e.getMessage());
            }
        }

        @Override
        public @Nullable String objective(JsonObject objective) {
            return check("objectives", objective);
        }

        @Override
        public @Nullable String reward(JsonObject reward) {
            return check("rewards", reward);
        }

        @Override
        public @Nullable String item(JsonElement item) {
            return check("icon", item);
        }

        @Override
        public @Nullable String text(JsonElement component) {
            return check("title", component);
        }
    }
}
