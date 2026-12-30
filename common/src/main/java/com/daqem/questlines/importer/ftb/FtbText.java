package com.daqem.questlines.importer.ftb;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Converts FTB Quests text to Questlines text.
 * <ul>
 *     <li>Formatting codes ({@code &l}, {@code &o}, {@code &n}, {@code &m}, {@code &r}, and the same with
 *     {@code §}) become the Markdown subset: {@code **bold**}, {@code *italic*}, {@code __underline__},
 *     {@code ~~strikethrough~~}.</li>
 *     <li>A line that uses colors, obfuscation or two styles at once cannot be written in that subset, so it becomes a
 *     JSON text component, which quest text accepts too.</li>
 *     <li>A line that is already a JSON text component is kept as one.</li>
 *     <li>{@code {@pagebreak}} becomes {@code ---}, the Questlines page break.</li>
 *     <li>{@code {image:...}} lines have no counterpart and are dropped (reported by the caller).</li>
 * </ul>
 * Characters that mean something in the Markdown subset are escaped, so plain text stays plain.
 */
public final class FtbText {

    /** The Questlines page break line. */
    public static final String PAGE_BREAK = "---";

    private static final String[] COLORS = {
            "black", "dark_blue", "dark_green", "dark_aqua", "dark_red", "dark_purple", "gold", "gray",
            "dark_gray", "blue", "green", "aqua", "red", "light_purple", "yellow", "white"
    };

    private FtbText() {
    }

    /** What a line became. Exactly one of {@code text} and {@code dropped} is set. */
    public record Line(@Nullable JsonElement text, @Nullable String dropped) {
        static Line of(JsonElement text) {
            return new Line(text, null);
        }

        static Line drop(String reason) {
            return new Line(null, reason);
        }
    }

    private static final class Segment {
        final StringBuilder text = new StringBuilder();
        @Nullable String color;
        boolean bold;
        boolean italic;
        boolean underlined;
        boolean strikethrough;
        boolean obfuscated;

        Segment copyStyle() {
            Segment next = new Segment();
            next.color = color;
            next.bold = bold;
            next.italic = italic;
            next.underlined = underlined;
            next.strikethrough = strikethrough;
            next.obfuscated = obfuscated;
            return next;
        }

        int decorations() {
            return (bold ? 1 : 0) + (italic ? 1 : 0) + (underlined ? 1 : 0) + (strikethrough ? 1 : 0);
        }
    }

    /** Converts one line of FTB text. */
    public static Line line(String raw) {
        String trimmed = raw.trim();
        if (trimmed.equalsIgnoreCase("{@pagebreak}")) {
            return Line.of(new JsonPrimitive(PAGE_BREAK));
        }
        if (trimmed.startsWith("{image:")) {
            return Line.drop("image line '" + trimmed + "'");
        }
        if ((trimmed.startsWith("{") && trimmed.endsWith("}")) || (trimmed.startsWith("[") && trimmed.endsWith("]"))) {
            try {
                JsonElement json = JsonParser.parseString(trimmed);
                if (json.isJsonObject() || json.isJsonArray()) {
                    return Line.of(json);
                }
            } catch (JsonParseException | IllegalStateException ignored) {
                // Not JSON after all; treat as text.
            }
        }
        return Line.of(text(raw));
    }

    /** Converts text with formatting codes: a Markdown string, or a JSON component when Markdown cannot hold it. */
    public static JsonElement text(String raw) {
        List<Segment> segments = segments(raw);
        boolean needsComponent = false;
        for (Segment segment : segments) {
            if (segment.text.isEmpty()) {
                continue;
            }
            if (segment.color != null || segment.obfuscated || segment.decorations() > 1) {
                needsComponent = true;
                break;
            }
        }
        return needsComponent ? component(segments) : new JsonPrimitive(markdown(segments));
    }

    /** Plain text without any formatting, for ids and report lines. */
    public static String plain(String raw) {
        StringBuilder out = new StringBuilder();
        for (Segment segment : segments(raw)) {
            out.append(segment.text);
        }
        return out.toString();
    }

    /** Text for a lang file: {@code &} codes become {@code §} codes, which the game renders in translations. */
    public static String legacy(String raw) {
        StringBuilder out = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == '\\' && i + 1 < raw.length() && raw.charAt(i + 1) == '&') {
                out.append('&');
                i++;
            } else if (c == '&' && i + 1 < raw.length() && isCode(raw.charAt(i + 1))) {
                out.append('§').append(Character.toLowerCase(raw.charAt(i + 1)));
                i++;
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    private static boolean isCode(char c) {
        return "0123456789abcdefklmnorABCDEFKLMNOR".indexOf(c) >= 0;
    }

    private static List<Segment> segments(String raw) {
        List<Segment> segments = new ArrayList<>();
        Segment current = new Segment();
        segments.add(current);
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == '\\' && i + 1 < raw.length() && raw.charAt(i + 1) == '&') {
                current.text.append('&');
                i++;
                continue;
            }
            if ((c == '&' || c == '§') && i + 1 < raw.length() && isCode(raw.charAt(i + 1))) {
                char code = Character.toLowerCase(raw.charAt(++i));
                Segment next = current.text.isEmpty() ? current : current.copyStyle();
                int colorIndex = Character.digit(code, 16);
                if (colorIndex >= 0) {
                    // Like vanilla, a color code also resets the styles.
                    next = current.text.isEmpty() ? current : new Segment();
                    next.bold = next.italic = next.underlined = next.strikethrough = next.obfuscated = false;
                    next.color = COLORS[colorIndex];
                } else {
                    switch (code) {
                        case 'l' -> next.bold = true;
                        case 'o' -> next.italic = true;
                        case 'n' -> next.underlined = true;
                        case 'm' -> next.strikethrough = true;
                        case 'k' -> next.obfuscated = true;
                        default -> {
                            next.color = null;
                            next.bold = next.italic = next.underlined = next.strikethrough = next.obfuscated = false;
                        }
                    }
                }
                if (next != current) {
                    segments.add(next);
                    current = next;
                }
                continue;
            }
            current.text.append(c);
        }
        return segments;
    }

    private static String markdown(List<Segment> segments) {
        StringBuilder out = new StringBuilder();
        for (Segment segment : segments) {
            String text = segment.text.toString();
            if (text.isEmpty()) {
                continue;
            }
            String marker = segment.bold ? "**" : segment.italic ? "*" : segment.underlined ? "__" : segment.strikethrough ? "~~" : "";
            if (marker.isEmpty() || text.isBlank()) {
                out.append(escape(text));
                continue;
            }
            int start = 0;
            int end = text.length();
            while (start < end && Character.isWhitespace(text.charAt(start))) {
                start++;
            }
            while (end > start && Character.isWhitespace(text.charAt(end - 1))) {
                end--;
            }
            out.append(text, 0, start).append(marker).append(escape(text.substring(start, end))).append(marker)
                    .append(text, end, text.length());
        }
        return out.toString();
    }

    private static JsonElement component(List<Segment> segments) {
        JsonArray extra = new JsonArray();
        for (Segment segment : segments) {
            if (segment.text.isEmpty()) {
                continue;
            }
            JsonObject part = new JsonObject();
            part.addProperty("text", segment.text.toString());
            if (segment.color != null) {
                part.addProperty("color", segment.color);
            }
            if (segment.bold) {
                part.addProperty("bold", true);
            }
            if (segment.italic) {
                part.addProperty("italic", true);
            }
            if (segment.underlined) {
                part.addProperty("underlined", true);
            }
            if (segment.strikethrough) {
                part.addProperty("strikethrough", true);
            }
            if (segment.obfuscated) {
                part.addProperty("obfuscated", true);
            }
            extra.add(part);
        }
        JsonObject root = new JsonObject();
        root.addProperty("text", "");
        root.add("extra", extra);
        return root;
    }

    /** Escapes the characters that start Markdown markup, so the text renders as written. */
    public static String escape(String text) {
        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '\\', '*', '`', '~' -> out.append('\\').append(c);
                case '_' -> {
                    boolean wordBefore = i > 0 && isWord(text.charAt(i - 1));
                    boolean wordAfter = i + 1 < text.length() && isWord(text.charAt(i + 1));
                    if (wordBefore && wordAfter) {
                        out.append(c);
                    } else {
                        out.append('\\').append(c);
                    }
                }
                case '[' -> out.append(i + 1 < text.length() && text.charAt(i + 1) == '[' ? "\\[" : "[");
                case '{' -> {
                    String rest = text.substring(i + 1).toLowerCase(Locale.ROOT);
                    out.append(rest.startsWith("item:") || rest.startsWith("key:") ? "\\{" : "{");
                }
                default -> out.append(c);
            }
        }
        return out.toString();
    }

    private static boolean isWord(char c) {
        return Character.isLetterOrDigit(c);
    }
}
