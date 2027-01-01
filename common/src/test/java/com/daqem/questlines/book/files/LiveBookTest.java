package com.daqem.questlines.book.files;

import com.daqem.questlines.book.BookProblem;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.parse.BookParser;
import com.daqem.questlines.support.TestQuests;
import com.mojang.serialization.JsonOps;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The files of the last book load that the editor, backups and {@code /questlines validate} read. Reloading itself
 * needs a server; what a load leaves behind does not.
 */
class LiveBookTest {

    /** Each load the listener was told about, as {old, new}. Listeners cannot be removed, so one is added for the class. */
    private static final List<BookFiles[]> LOADS = new ArrayList<>();

    @TempDir
    Path temp;
    private @Nullable BookFiles previous;

    @BeforeAll
    static void listen() {
        TestQuests.registerTypes();
        LiveBook.listen((old, files) -> LOADS.add(new BookFiles[]{old, files}));
    }

    @BeforeEach
    void start() {
        previous = LiveBook.files();
        LiveBook.clear();
        LOADS.clear();
    }

    @AfterEach
    void restore() {
        LiveBook.clear();
        if (previous != null) {
            LiveBook.replace(previous);
        }
    }

    @Test
    void beforeTheFirstLoadThereIsNothingToRead() {
        assertNull(LiveBook.files());
        assertNull(LiveBook.idleFiles());
        assertNull(LiveBook.documents());
        assertFalse(LiveBook.reloading());
        assertTrue(LiveBook.lint(new QuestBook(List.of(), List.of(), List.of())).isEmpty());
    }

    @Test
    void eachLoadReplacesTheFilesAndTellsListenersWhatItReplaced() {
        BookFiles first = new BookFiles(temp.resolve("first"));
        BookFiles second = new BookFiles(temp.resolve("second"));

        LiveBook.loaded(first);
        assertSame(first, LiveBook.files());
        assertSame(first, LiveBook.idleFiles(), "No reload is running");
        assertSame(first.documents, LiveBook.documents());

        LiveBook.loaded(second);
        assertSame(second, LiveBook.files());

        assertEquals(2, LOADS.size());
        assertNull(LOADS.get(0)[0], "The first load replaced nothing");
        assertSame(first, LOADS.get(0)[1]);
        assertSame(first, LOADS.get(1)[0]);
        assertSame(second, LOADS.get(1)[1]);
    }

    @Test
    void replacingTheFilesDoesNotCountAsALoad() {
        BookFiles loaded = new BookFiles(temp.resolve("loaded"));
        BookFiles reread = new BookFiles(temp.resolve("reread"));
        LiveBook.loaded(loaded);
        LOADS.clear();

        LiveBook.replace(reread);

        assertSame(reread, LiveBook.files());
        assertTrue(LOADS.isEmpty(), "Listeners only hear about loads");
    }

    @Test
    void clearingForgetsTheFiles() {
        LiveBook.loaded(new BookFiles(temp.resolve("book")));
        LiveBook.clear();

        assertNull(LiveBook.files());
        assertNull(LiveBook.documents());
        assertFalse(LiveBook.reloading());
    }

    @Test
    void lintLocatesProblemsInTheFilesTheyCameFrom() throws Exception {
        Path root = temp.resolve("book");
        Files.createDirectories(root.resolve("pack/line"));
        Files.writeString(root.resolve("pack/line/a.yaml"), """
                title: A
                objectives:
                  - type: test:dummy
                """);
        BookFiles files = new BookFiles(root);
        files.readOverrides();
        QuestBook book = new BookParser(JsonOps.INSTANCE).parse(files.documents);

        List<BookProblem> problems = LiveBook.lint(book, files);
        BookProblem noRewards = problems.stream().filter(p -> p.message().equals("Quest has no rewards")).findFirst().orElseThrow();
        assertEquals("config/questlines/book/pack/line/a.yaml", noRewards.file());
        assertFalse(noRewards.error(), "Lint findings are warnings");

        assertTrue(LiveBook.lint(book).isEmpty(), "Without a load there are no live files to lint");
        LiveBook.loaded(files);
        assertEquals(problems, LiveBook.lint(book), "The live files are linted once loaded");
    }
}
