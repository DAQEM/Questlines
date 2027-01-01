package com.daqem.questlines.importer.snbt;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Function;

/**
 * Reads the relaxed SNBT dialect used by FTB mods for their config and quest files into a JSON tree.
 * <ul>
 *     <li>Compounds {@code { key: value }} with entries separated by commas or line breaks; keys are bare words or
 *     quoted, and {@code =} may stand for {@code :}.</li>
 *     <li>Lists {@code [a, b]} and typed arrays {@code [I; 1, 2]}, {@code [L; ...]}, {@code [B; ...]}.</li>
 *     <li>Strings in double or single quotes with backslash escapes, or bare words.</li>
 *     <li>Numbers with an optional type suffix ({@code 1b}, {@code 2s}, {@code 3L}, {@code 1.5f}, {@code 2.0d}),
 *     {@code true} and {@code false}, and {@code NaN} / {@code Infinity}.</li>
 *     <li>Lines whose first non-blank characters are {@code //} or {@code #} are comments.</li>
 * </ul>
 * Numbers keep their Java type (byte, short, int, long, float, double), so callers can tell {@code 1b} from {@code 1}.
 */
public final class Snbt {

    private final String text;
    private int position;

    private Snbt(String text) {
        this.text = stripComments(text);
    }

    /** Parses a document whose root is a compound. */
    public static JsonObject parse(String text) {
        Snbt parser = new Snbt(text);
        char first = parser.nextNonSpace();
        if (first != '{') {
            throw parser.error("Expected '{' at the start of the document");
        }
        JsonObject root = parser.readCompound();
        parser.skipSpace();
        if (parser.position < parser.text.length()) {
            throw parser.error("Unexpected text after the end of the document");
        }
        return root;
    }

    /** Parses one value, such as {@code "text"}, {@code 3L} or {@code {id: "minecraft:stone"}}. */
    public static JsonElement parseValue(String text) {
        Snbt parser = new Snbt(text);
        JsonElement value = parser.readValue(parser.nextNonSpace());
        parser.skipSpace();
        if (parser.position < parser.text.length()) {
            throw parser.error("Unexpected text after the value");
        }
        return value;
    }

    public static JsonObject read(Path file) throws IOException {
        String content = Files.readString(file, StandardCharsets.UTF_8);
        if (!content.isEmpty() && content.charAt(0) == '﻿') {
            content = content.substring(1);
        }
        try {
            return parse(content);
        } catch (SnbtException e) {
            throw new SnbtException(file.getFileName() + ": " + e.getMessage());
        }
    }

    private static String stripComments(String text) {
        StringBuilder out = new StringBuilder(text.length());
        for (String line : text.split("\n", -1)) {
            String trimmed = line.trim();
            if (!trimmed.startsWith("//") && !trimmed.startsWith("#")) {
                out.append(line);
            }
            out.append('\n');
        }
        return out.toString();
    }

    private SnbtException error(String message) {
        int line = 1;
        int column = 1;
        for (int i = 0; i < Math.min(position, text.length()); i++) {
            if (text.charAt(i) == '\n') {
                line++;
                column = 1;
            } else {
                column++;
            }
        }
        return new SnbtException(message + " at line " + line + ", column " + column);
    }

    private char next() {
        if (position >= text.length()) {
            throw error("Unexpected end of file");
        }
        return text.charAt(position++);
    }

    private void skipSpace() {
        while (position < text.length() && text.charAt(position) <= ' ') {
            position++;
        }
    }

    private char nextNonSpace() {
        skipSpace();
        return next();
    }

    private JsonElement readValue(char first) {
        switch (first) {
            case '{':
                return readCompound();
            case '[':
                return readCollection();
            case '"':
            case '\'':
                return new JsonPrimitive(readQuoted(first));
            default:
                break;
        }
        if (!isWordChar(first)) {
            position--;
            throw error("Unexpected character '" + first + "'");
        }
        return word(readWord(first));
    }

    private JsonObject readCompound() {
        JsonObject object = new JsonObject();
        while (true) {
            char c = nextNonSpace();
            if (c == '}') {
                return object;
            }
            if (c == ',') {
                continue;
            }
            String key;
            if (c == '"' || c == '\'') {
                key = readQuoted(c);
            } else if (isWordChar(c)) {
                key = readWord(c);
            } else {
                position--;
                throw error("Expected a key, got '" + c + "'");
            }
            char separator = nextNonSpace();
            if (separator != ':' && separator != '=') {
                position--;
                throw error("Expected ':' after key '" + key + "'");
            }
            object.add(key, readValue(nextNonSpace()));
        }
    }

    private JsonArray readCollection() {
        int start = position;
        skipSpace();
        if (position + 1 < text.length()) {
            char type = Character.toLowerCase(text.charAt(position));
            int after = position + 1;
            while (after < text.length() && text.charAt(after) <= ' ') {
                after++;
            }
            if ((type == 'i' || type == 'l' || type == 'b') && after < text.length() && text.charAt(after) == ';') {
                position = after + 1;
                return readTypedArray(type);
            }
        }
        position = start;
        JsonArray array = new JsonArray();
        while (true) {
            char c = nextNonSpace();
            if (c == ']') {
                return array;
            }
            if (c == ',') {
                continue;
            }
            array.add(readValue(c));
        }
    }

    private JsonArray readTypedArray(char type) {
        JsonArray array = new JsonArray();
        while (true) {
            char c = nextNonSpace();
            if (c == ']') {
                return array;
            }
            if (c == ',') {
                continue;
            }
            JsonElement value = readValue(c);
            if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
                throw error("Typed arrays may only hold numbers");
            }
            Number number = value.getAsNumber();
            array.add(switch (type) {
                case 'i' -> new JsonPrimitive(number.intValue());
                case 'l' -> new JsonPrimitive(number.longValue());
                default -> new JsonPrimitive(number.byteValue());
            });
        }
    }

    private String readWord(char first) {
        StringBuilder builder = new StringBuilder().append(first);
        while (position < text.length() && isWordChar(text.charAt(position))) {
            builder.append(text.charAt(position++));
        }
        return builder.toString();
    }

    private String readQuoted(char quote) {
        StringBuilder builder = new StringBuilder();
        while (true) {
            char c = next();
            if (c == '\n') {
                throw error("Line break inside a quoted string");
            }
            if (c == quote) {
                return builder.toString();
            }
            if (c == '\\') {
                char escaped = next();
                builder.append(switch (escaped) {
                    case 'n' -> '\n';
                    case 't' -> '\t';
                    case 'r' -> '\r';
                    case 'b' -> '\b';
                    case 'f' -> '\f';
                    default -> escaped;
                });
            } else {
                builder.append(c);
            }
        }
    }

    private static boolean isWordChar(char c) {
        return Character.isLetterOrDigit(c) || c == '.' || c == '_' || c == '-' || c == '+' || c == '∞';
    }

    /** A bare word: a boolean, a number with its type suffix, or else a string. */
    static JsonElement word(String word) {
        switch (word) {
            case "true":
                return new JsonPrimitive(true);
            case "false":
                return new JsonPrimitive(false);
            case "null", "end", "END":
                return JsonNull.INSTANCE;
            case "NaN", "NaNd":
                return new JsonPrimitive(Double.NaN);
            case "NaNf":
                return new JsonPrimitive(Float.NaN);
            case "Infinity", "Infinityd", "+Infinity", "+Infinityd", "∞", "∞d", "+∞", "+∞d":
                return new JsonPrimitive(Double.POSITIVE_INFINITY);
            case "-Infinity", "-Infinityd", "-∞", "-∞d":
                return new JsonPrimitive(Double.NEGATIVE_INFINITY);
            case "Infinityf", "+Infinityf", "∞f", "+∞f":
                return new JsonPrimitive(Float.POSITIVE_INFINITY);
            case "-Infinityf", "-∞f":
                return new JsonPrimitive(Float.NEGATIVE_INFINITY);
            default:
                break;
        }
        Number number = number(word);
        return number != null ? new JsonPrimitive(number) : new JsonPrimitive(word);
    }

    private static Number number(String word) {
        if (word.isEmpty()) {
            return null;
        }
        Number whole = parseOrNull(word, Integer::parseInt);
        if (whole != null) {
            return whole;
        }
        char last = Character.toLowerCase(word.charAt(word.length() - 1));
        String body = word.substring(0, word.length() - 1);
        return switch (last) {
            case 'b' -> parseOrNull(body, s -> (byte) Integer.parseInt(s));
            case 's' -> parseOrNull(body, s -> (short) Integer.parseInt(s));
            case 'l' -> parseOrNull(body, Long::parseLong);
            case 'f' -> parseOrNull(body, Float::parseFloat);
            case 'd' -> parseOrNull(body, Double::parseDouble);
            default -> Character.isDigit(last) || last == '.' ? parseOrNull(word, Double::parseDouble) : null;
        };
    }

    /** Runs {@code parser}, or returns null when the text is not a number of that type. */
    private static Number parseOrNull(String text, Function<String, Number> parser) {
        try {
            return parser.apply(text);
        } catch (NumberFormatException notANumber) {
            return null;
        }
    }

    /** A syntax error, with the line and column where it was found. */
    public static final class SnbtException extends RuntimeException {
        public SnbtException(String message) {
            super(message);
        }
    }
}
