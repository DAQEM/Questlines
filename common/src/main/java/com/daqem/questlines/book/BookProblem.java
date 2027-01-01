package com.daqem.questlines.book;

import com.daqem.questlines.book.files.BookFiles;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * A problem found while loading the quest book, shown in logs and to editors.
 *
 * @param source   the questline, quest or reward table the problem is about
 * @param error    true for errors (the object was skipped), false for warnings
 * @param message  human readable message
 * @param document the book document (file id) the problem is in, for example {@code ns:line/_questline} for a
 *                 questline; null when unknown
 * @param field    path of the field inside the document, such as {@code objectives[1].item}; null for the whole file
 * @param file     the file the document was read from, filled in by {@link BookFiles#locate}
 * @param line     one-based line of {@code field} in {@code file}, or 0 when unknown
 */
public record BookProblem(Identifier source, boolean error, String message, @Nullable Identifier document,
                          @Nullable String field, @Nullable String file, int line) {

    public BookProblem(Identifier source, boolean error, String message) {
        this(source, error, message, source, null, null, 0);
    }

    /** A problem in the document named like its source (quests), at a field. */
    public BookProblem(Identifier source, boolean error, String message, @Nullable String field) {
        this(source, error, message, source, field, null, 0);
    }

    public BookProblem inDocument(@Nullable Identifier document) {
        return new BookProblem(source, error, message, document, field, file, line);
    }

    public BookProblem at(@Nullable String field) {
        return new BookProblem(source, error, message, document, field, file, line);
    }

    public BookProblem located(@Nullable String file, int line) {
        return new BookProblem(source, error, message, document, field, file, line);
    }

    /** {@code file:line}, {@code file}, or empty when unknown. */
    public String location() {
        if (file == null) {
            return "";
        }
        return line > 0 ? file + ":" + line : file;
    }

    @Override
    public String toString() {
        StringBuilder out = new StringBuilder(error ? "[error] " : "[warning] ").append(source);
        String location = location();
        if (!location.isEmpty() || field != null) {
            out.append(" (");
            out.append(location);
            if (field != null) {
                out.append(location.isEmpty() ? "" : " ").append("at ").append(field);
            }
            out.append(')');
        }
        return out.append(": ").append(message).toString();
    }
}
