package com.daqem.questlines.book.parse;

import com.google.gson.JsonParseException;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A parse error that knows the path of the field it is about, such as {@code objectives[1].item}. Parsers wrap the
 * parts of a document they read with {@link #at}, so nested errors build up the full path. Errors from code that does
 * not know its field (Gson helpers, codecs) get their last segment from the message.
 */
public final class FieldException extends JsonParseException {

    /** Messages that name the field they are about; the last match in a message wins. */
    private static final List<Pattern> FIELD_PATTERNS = List.of(
            Pattern.compile("Invalid '([a-z0-9_]+)'"),
            Pattern.compile("Missing ([a-z0-9_]+), expected"),
            Pattern.compile("Expected ([a-z0-9_]+) to be"),
            Pattern.compile("'([a-z0-9_]+)' (?:must|cannot|is|needs|has)"),
            Pattern.compile("Missing '([a-z0-9_]+)'"),
            Pattern.compile(" in '([a-z0-9_]+)'"),
            Pattern.compile("^Unknown (item|block|entity|effect|stat|dimension|biome|structure) '"));

    private final String field;

    public FieldException(String field, String message) {
        super(message);
        this.field = field;
    }

    public FieldException(String field, String message, Throwable cause) {
        super(message, cause);
        this.field = field;
    }

    public String field() {
        return field;
    }

    /** Runs {@code work}, adding {@code field} in front of the path of any error it throws. */
    public static <T> T at(String field, Supplier<T> work) {
        try {
            return work.get();
        } catch (RuntimeException e) {
            String inner = fieldOf(e);
            // A field guessed from a message that names the field being read ("'claim' must be ...") adds nothing.
            boolean repeated = !(e instanceof FieldException) && (field.equals(inner) || field.endsWith("." + inner));
            throw new FieldException(inner == null || repeated ? field : join(field, inner), String.valueOf(e.getMessage()), e);
        }
    }

    public static void run(String field, Runnable work) {
        at(field, () -> {
            work.run();
            return null;
        });
    }

    /** The field path of an error: exact for {@link FieldException}, otherwise guessed from the message. */
    public static @Nullable String fieldOf(Throwable e) {
        if (e instanceof FieldException field) {
            return field.field;
        }
        return guess(e.getMessage());
    }

    static @Nullable String guess(@Nullable String message) {
        if (message == null) {
            return null;
        }
        String best = null;
        int bestStart = -1;
        for (Pattern pattern : FIELD_PATTERNS) {
            Matcher matcher = pattern.matcher(message);
            while (matcher.find()) {
                if (matcher.start() > bestStart) {
                    bestStart = matcher.start();
                    best = matcher.group(1);
                }
            }
        }
        return best;
    }

    static String join(String parent, String child) {
        if (parent.isEmpty()) {
            return child;
        }
        return child.startsWith("[") ? parent + child : parent + "." + child;
    }
}
