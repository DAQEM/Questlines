package com.daqem.questlines.book.files;

import com.daqem.yamlconfig.api.node.IConfigNode;
import com.daqem.yamlconfig.api.node.IListNode;
import com.daqem.yamlconfig.api.node.IMapNode;
import com.daqem.yamlconfig.api.yaml.YamlDocument;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * Line numbers of the fields of a book file, keyed by field path ({@code objectives[1].item}). YAML positions come
 * from YamlConfig's source marks; JSON is scanned here. Both are best effort: a file that does not parse gives what
 * was found before the error.
 */
public final class SourceLines {

    private final Map<String, Integer> lines;

    private SourceLines(Map<String, Integer> lines) {
        this.lines = lines;
    }

    public static SourceLines of(String name, String text) {
        Map<String, Integer> lines = new HashMap<>();
        try {
            if (BookFormat.isYaml(name)) {
                yaml(YamlDocument.parse(name, text).root(), lines);
            } else {
                new JsonScanner(text, lines).document();
            }
        } catch (RuntimeException ignored) {
            // Syntax errors are reported by the loader with their own position.
        }
        return new SourceLines(lines);
    }

    /**
     * The line of {@code field}, or of the closest parent that exists in the file ({@code objectives[1]} for
     * {@code objectives[1].item} when the item is missing). 0 when nothing matches.
     */
    public int line(@Nullable String field) {
        String path = field;
        while (path != null && !path.isEmpty()) {
            Integer line = lines.get(path);
            if (line != null) {
                return line;
            }
            path = parent(path);
        }
        return 0;
    }

    public boolean has(String field) {
        return lines.containsKey(field);
    }

    static @Nullable String parent(String path) {
        int dot = path.lastIndexOf('.');
        int bracket = path.lastIndexOf('[');
        int cut = Math.max(dot, bracket);
        return cut <= 0 ? null : path.substring(0, cut);
    }

    private static void yaml(IConfigNode node, Map<String, Integer> lines) {
        node.sourceMark().ifPresent(mark -> {
            String field = mark.field();
            if (field.startsWith("$.")) {
                lines.putIfAbsent(field.substring(2), mark.line());
            } else if (field.startsWith("$[")) {
                lines.putIfAbsent(field.substring(1), mark.line());
            }
        });
        if (node instanceof IMapNode map) {
            for (Map.Entry<String, IConfigNode> entry : map.entrySet()) {
                yaml(entry.getValue(), lines);
            }
        } else if (node instanceof IListNode list) {
            for (int i = 0; i < list.size(); i++) {
                yaml(list.get(i), lines);
            }
        }
    }

    /** A small JSON reader that records the line of every key (and list element) by path. */
    private static final class JsonScanner {
        private final String text;
        private final Map<String, Integer> lines;
        private int pos;
        private int line = 1;

        JsonScanner(String text, Map<String, Integer> lines) {
            this.text = text;
            this.lines = lines;
        }

        void document() {
            value("");
        }

        private void value(String path) {
            skip();
            if (!path.isEmpty()) {
                lines.putIfAbsent(path, line);
            }
            char c = peek();
            if (c == '{') {
                pos++;
                skip();
                if (peek() == '}') {
                    pos++;
                    return;
                }
                while (true) {
                    skip();
                    int keyLine = line;
                    String key = string();
                    skip();
                    expect(':');
                    String child = path.isEmpty() ? key : path + "." + key;
                    lines.putIfAbsent(child, keyLine);
                    value(child);
                    skip();
                    if (peek() == ',') {
                        pos++;
                        continue;
                    }
                    expect('}');
                    return;
                }
            } else if (c == '[') {
                pos++;
                skip();
                if (peek() == ']') {
                    pos++;
                    return;
                }
                for (int index = 0; ; index++) {
                    value(path + "[" + index + "]");
                    skip();
                    if (peek() == ',') {
                        pos++;
                        continue;
                    }
                    expect(']');
                    return;
                }
            } else if (c == '"') {
                string();
            } else {
                while (pos < text.length() && ",}] \t\r\n".indexOf(text.charAt(pos)) < 0) {
                    pos++;
                }
            }
        }

        private String string() {
            expect('"');
            StringBuilder out = new StringBuilder();
            while (pos < text.length()) {
                char c = text.charAt(pos++);
                if (c == '"') {
                    return out.toString();
                }
                if (c == '\\' && pos < text.length()) {
                    char escaped = text.charAt(pos++);
                    out.append(escaped == 'n' ? '\n' : escaped);
                    continue;
                }
                if (c == '\n') {
                    line++;
                }
                out.append(c);
            }
            throw new IllegalStateException("Unterminated string");
        }

        private void skip() {
            while (pos < text.length()) {
                char c = text.charAt(pos);
                if (c == '\n') {
                    line++;
                    pos++;
                } else if (Character.isWhitespace(c)) {
                    pos++;
                } else if (c == '/' && pos + 1 < text.length() && text.charAt(pos + 1) == '/') {
                    while (pos < text.length() && text.charAt(pos) != '\n') {
                        pos++;
                    }
                } else {
                    return;
                }
            }
        }

        private char peek() {
            if (pos >= text.length()) {
                throw new IllegalStateException("Unexpected end");
            }
            return text.charAt(pos);
        }

        private void expect(char c) {
            if (peek() != c) {
                throw new IllegalStateException("Expected " + c);
            }
            pos++;
        }
    }
}
