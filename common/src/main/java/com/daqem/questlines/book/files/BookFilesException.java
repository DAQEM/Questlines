package com.daqem.questlines.book.files;

import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Locale;

/**
 * An expected refusal of a book or template file operation: an invalid name, an unknown backup, files that changed on
 * disk, a book that is reloading. Callers show {@link #text()} to the user and do not log it as a failure;
 * {@link java.io.IOException} stays for real filesystem faults.
 */
public final class BookFilesException extends RuntimeException {

    private final String key;
    private final String fallback;
    private final List<String> args;

    /** {@code fallback} is the English text, a format string for {@code args} like the lang file entry. */
    public BookFilesException(String key, String fallback, String... args) {
        super(String.format(Locale.ROOT, fallback, (Object[]) args));
        this.key = key;
        this.fallback = fallback;
        this.args = List.of(args);
    }

    /** The translation key. */
    public String key() {
        return key;
    }

    public List<String> args() {
        return args;
    }

    /** The translated message, with the English text where the client has no translation (the server console). */
    public Component text() {
        return Component.translatableWithFallback(key, fallback, args.toArray());
    }
}
