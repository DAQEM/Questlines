package com.daqem.questlines.book;

import com.daqem.knot.api.platform.Platform;
import com.daqem.questlines.Questlines;
import com.daqem.questlines.api.QuestlinesEvents;
import com.daqem.questlines.book.files.LiveBook;
import com.daqem.questlines.book.parse.BookParser;
import com.daqem.questlines.book.files.BookFiles;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.nio.file.Path;

/**
 * Loads the quest book from {@code data/<namespace>/questlines/} in datapacks and mods, then from
 * {@code config/questlines/book/<namespace>/}. A config file overrides a datapack file with the same id.
 */
public class BookLoader extends SimplePreparableReloadListener<BookFiles> {

    public static final String DIRECTORY = "questlines";

    private final HolderLookup.Provider registries;

    public BookLoader(HolderLookup.Provider registries) {
        this.registries = registries;
    }

    public static Path configDirectory() {
        return Platform.INFO.getConfigFolder().resolve(Questlines.MOD_ID).resolve("book");
    }

    @Override
    protected @NotNull BookFiles prepare(ResourceManager manager, ProfilerFiller profiler) {
        return read(manager);
    }

    /** Reads the book documents of the packs in {@code manager} and the config overrides. */
    public static BookFiles read(ResourceManager manager) {
        BookFiles files = new BookFiles(configDirectory());
        files.readPacks(manager);
        try {
            files.readOverrides();
        } catch (IOException e) {
            files.errors.add(new BookProblem(Questlines.API.getId("book"), true, e.toString()));
        }
        return files;
    }

    @Override
    protected void apply(BookFiles files, ResourceManager resourceManager, ProfilerFiller profiler) {
        BookTranslations translations = new BookTranslations(files.lang);
        BookTranslations.set(translations);
        BookParser parser = new BookParser(registries.createSerializationContext(JsonOps.INSTANCE))
                .locator(files::locate).translations(translations::has);
        parser.problems().addAll(files.errors);
        QuestBook book = parser.parse(files.documents);
        LiveBook.loaded(files);
        for (BookProblem problem : book.problems()) {
            if (problem.error()) {
                Questlines.API.LOGGER.error("Quest book: {}", problem);
            } else {
                Questlines.API.LOGGER.warn("Quest book: {}", problem);
            }
        }
        Questlines.API.LOGGER.info("Loaded {} quests in {} questlines", book.quests().size(), book.questlines().size());
        QuestBook.set(book);
        QuestlinesEvents.BOOK_RELOADED.invoker().onBookReloaded(book);
    }
}
