package com.daqem.questlines.editor;

import com.daqem.questlines.Questlines;
import com.daqem.questlines.book.BookLoader;
import com.daqem.questlines.book.files.BookFormat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;

/**
 * Notices changes to the book override folder ({@code config/questlines/book/}) made outside the game, by comparing
 * the modification time and size of every book file with those seen at the last load or check.
 */
final class BookFolderWatch {

    /** Ticks between two checks while an editor is open: two seconds. */
    private static final int INTERVAL = 40;

    private Map<String, Long> stamps = Map.of();
    private int timer;

    /** Counts a tick; true once every {@link #INTERVAL} ticks. */
    boolean due() {
        if (++timer >= INTERVAL) {
            timer = 0;
            return true;
        }
        return false;
    }

    /** Takes the folder as it is now as the starting point, after a load. */
    void reset() {
        stamps = scan();
    }

    void clear() {
        stamps = Map.of();
    }

    /** Whether the folder changed since the last load or check; the current state becomes the new starting point. */
    boolean changed() {
        Map<String, Long> now = scan();
        if (now.equals(stamps)) {
            return false;
        }
        stamps = now;
        return true;
    }

    private static Map<String, Long> scan() {
        Path root = BookLoader.configDirectory();
        Map<String, Long> result = new TreeMap<>();
        if (!Files.isDirectory(root)) {
            return result;
        }
        try (var paths = Files.walk(root)) {
            for (Path path : paths.filter(p -> Files.isRegularFile(p, LinkOption.NOFOLLOW_LINKS) && BookFormat.supported(p.toString())).toList()) {
                result.put(root.relativize(path).toString(), Files.getLastModifiedTime(path).toMillis() * 31 + Files.size(path));
            }
        } catch (IOException e) {
            Questlines.API.LOGGER.debug("Cannot scan the book folder: {}", e.toString());
        }
        return result;
    }
}
