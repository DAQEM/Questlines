package com.daqem.questlines.book;

import com.google.gson.JsonParseException;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Reads and names the enum settings of book files. Book files write a constant in lower case, such as
 * {@code auto_silent} for {@link ClaimMode#AUTO_SILENT}.
 */
public final class BookEnums {

    private BookEnums() {
    }

    /**
     * The constant named {@code value}, ignoring case and surrounding spaces. Any other value is an error that names
     * {@code field} and lists the allowed values, such as {@code 'scope' must be player, team or server, not 'guild'}.
     */
    public static <E extends Enum<E>> E parse(E[] values, String field, String value) {
        String wanted = value.trim();
        for (E constant : values) {
            if (constant.name().equalsIgnoreCase(wanted)) {
                return constant;
            }
        }
        throw invalid(field, value, names(values));
    }

    /** The error for a value of {@code field} that is not one of {@code allowed}. */
    public static JsonParseException invalid(String field, String value, List<String> allowed) {
        String list = allowed.size() == 1 ? allowed.getFirst()
                : String.join(", ", allowed.subList(0, allowed.size() - 1)) + " or " + allowed.getLast();
        return new JsonParseException("'" + field + "' must be " + list + ", not '" + value + "'");
    }

    /** The name a book file uses for a constant. */
    public static String name(Enum<?> constant) {
        return constant.name().toLowerCase(Locale.ROOT);
    }

    /** The names a book file can use for the constants, in declaration order. */
    public static List<String> names(Enum<?>[] values) {
        List<String> names = new ArrayList<>(values.length);
        for (Enum<?> constant : values) {
            names.add(name(constant));
        }
        return names;
    }
}
