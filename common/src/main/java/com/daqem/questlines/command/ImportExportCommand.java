package com.daqem.questlines.command;

import com.daqem.questlines.Questlines;
import com.daqem.questlines.api.QuestlinesPermissions;
import com.daqem.questlines.book.BookLoader;
import com.daqem.questlines.book.BookTranslations;
import com.daqem.questlines.book.files.LiveBook;
import com.daqem.questlines.editor.ArcCatalog;
import com.daqem.questlines.book.parse.Definitions;
import com.daqem.questlines.editor.LangExport;
import com.daqem.questlines.importer.BookImporter;
import com.daqem.questlines.importer.BookImporters;
import com.daqem.questlines.importer.ImportService;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.network.chat.Component;

import java.io.IOException;

import static com.daqem.questlines.command.QuestlinesCommand.text;

/**
 * {@code /questlines import <importer> [--dry-run|progress] [path]} brings another mod's quest book or progress in;
 * {@code /questlines export lang|schema|docs} writes book translations or the editor definitions to
 * {@code config/questlines/export}.
 */
final class ImportExportCommand {

    private static final SuggestionProvider<CommandSourceStack> IMPORTERS = SuggestionProviders.serverOnly((server, context, builder) ->
            SuggestionContext.suggest(BookImporters.all().stream().map(BookImporter::id), builder));

    private ImportExportCommand() {
    }

    static LiteralArgumentBuilder<CommandSourceStack> importBook() {
        return Commands.literal("import").requires(QuestlinesPermissions.IMPORT.require())
                .then(Commands.argument("importer", StringArgument.word()).suggests(IMPORTERS)
                        .executes(c -> ImportService.importBook(c.getSource(), importer(c), null, false))
                        .then(Commands.literal("--dry-run")
                                .executes(c -> ImportService.importBook(c.getSource(), importer(c), null, true))
                                .then(Commands.argument("path", StringArgument.greedyString())
                                        .executes(c -> ImportService.importBook(c.getSource(), importer(c), path(c), true))))
                        .then(Commands.literal("progress")
                                .executes(c -> ImportService.importProgress(c.getSource(), importer(c), null))
                                .then(Commands.argument("path", StringArgument.greedyString())
                                        .executes(c -> ImportService.importProgress(c.getSource(), importer(c), path(c)))))
                        .then(Commands.argument("path", StringArgument.greedyString())
                                .executes(c -> ImportService.importBook(c.getSource(), importer(c), path(c), false))));
    }

    static LiteralArgumentBuilder<CommandSourceStack> export() {
        return Commands.literal("export")
                .requires(QuestlinesPermissions.EXPORT.require())
                .then(Commands.literal("lang").executes(c -> exportLang(c.getSource())))
                .then(Commands.literal("schema").executes(c -> exportDefinitions(c.getSource(), false)))
                .then(Commands.literal("docs").executes(c -> exportDefinitions(c.getSource(), true)));
    }

    private static String importer(CommandContext<CommandSourceStack> context) {
        return StringArgument.getString(context, "importer");
    }

    private static String path(CommandContext<CommandSourceStack> context) {
        return StringArgument.getString(context, "path");
    }

    private static int exportDefinitions(CommandSourceStack source, boolean docs) {
        try {
            var path = Definitions.export(BookLoader.configDirectory().resolveSibling("export"), docs,
                    ArcCatalog.addTo(Definitions.catalog()));
            source.sendSuccess(() -> text("export", "Exported %s", path.toString()), false);
            return 1;
        } catch (IOException e) {
            return exportFailed(source, e);
        }
    }

    private static int exportFailed(CommandSourceStack source, IOException e) {
        Questlines.API.LOGGER.warn("Export failed", e);
        source.sendFailure(text("export_failed", "Export failed: %s", String.valueOf(e.getMessage())));
        return 0;
    }

    /** {@code /questlines export lang}: every book text under its derived lang key, see {@link LangExport}. */
    private static int exportLang(CommandSourceStack source) {
        var documents = LiveBook.documents();
        if (documents == null) {
            source.sendFailure(Component.translatable("questlines.editor.busy"));
            return 0;
        }
        try {
            var existing = BookTranslations.current().language("en_us");
            int keys = LangExport.entries(documents, existing).size();
            var path = LangExport.export(BookLoader.configDirectory().resolveSibling("export"), documents, existing);
            source.sendSuccess(() -> text("export_lang", "Exported %s translation key(s) to %s", keys, path.toString()), false);
            return keys;
        } catch (IOException e) {
            return exportFailed(source, e);
        }
    }
}
