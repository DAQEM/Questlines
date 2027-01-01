package com.daqem.questlines.book.files;

import com.daqem.questlines.Questlines;
import com.daqem.questlines.book.BookLint;
import com.daqem.questlines.book.BookProblem;
import com.daqem.questlines.book.BookTranslations;
import com.daqem.questlines.book.QuestBook;
import com.google.gson.JsonObject;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * The book files of the last load. The book loader sets them; backups, import and export, {@code /questlines validate}
 * and the editor read them here. Server thread only.
 */
public final class LiveBook {

    /** Told after every book load. */
    @FunctionalInterface
    public interface Listener {
        /** {@code old} is the files the load replaced, null for the first load. */
        void loaded(@Nullable BookFiles old, BookFiles files);
    }

    private static final List<Listener> LISTENERS = new CopyOnWriteArrayList<>();
    private static @Nullable BookFiles files;
    private static boolean reloading;

    private LiveBook() {
    }

    /** Adds a listener for every later book load. */
    public static void listen(Listener listener) {
        LISTENERS.add(listener);
    }

    /** Called by the book loader after every load. */
    public static void loaded(BookFiles fresh) {
        BookFiles old = files;
        files = fresh;
        reloading = false;
        for (Listener listener : LISTENERS) {
            listener.loaded(old, fresh);
        }
    }

    /** Replaces the files without a reload, when the editor re-read override files that changed on disk. */
    public static void replace(BookFiles fresh) {
        files = fresh;
    }

    /** Called when the server stops. */
    public static void clear() {
        files = null;
        reloading = false;
    }

    /** The files of the loaded book, or null before the first load. */
    public static @Nullable BookFiles files() {
        return files;
    }

    /** The files of the loaded book, or null before the first load and while the book reloads. */
    public static @Nullable BookFiles idleFiles() {
        return reloading ? null : files;
    }

    /** The documents of the loaded book, or null before the first load. */
    public static @Nullable Map<Identifier, JsonObject> documents() {
        BookFiles current = files;
        return current == null ? null : current.documents;
    }

    /** Whether a reload started by {@link #reload} is still running. */
    public static boolean reloading() {
        return reloading;
    }

    /** Reloads data packs, which reloads the book. Returns 0 if a reload is already running. */
    public static int reload(MinecraftServer server) {
        if (reloading) {
            return 0;
        }
        reloading = true;
        server.reloadResources(server.getPackRepository().getSelectedIds()).whenCompleteAsync((ignored, failure) -> {
            reloading = false;
            if (failure != null) {
                Questlines.API.LOGGER.error("Quest book reload failed", failure);
            }
        }, server);
        return 1;
    }

    /**
     * The extra checks of {@link BookLint} for the loaded book, located in their files; empty before the first load.
     * Used by {@code /questlines validate}.
     */
    public static List<BookProblem> lint(QuestBook book) {
        BookFiles current = files;
        return current == null ? List.of() : lint(book, current);
    }

    /** The extra checks of {@link BookLint} for {@code book} read from {@code files}, located in their files. */
    public static List<BookProblem> lint(QuestBook book, BookFiles files) {
        return BookLint.lint(book, files.documents, BookTranslations::known, BookTranslations.current()).stream()
                .map(files::locate).toList();
    }
}
