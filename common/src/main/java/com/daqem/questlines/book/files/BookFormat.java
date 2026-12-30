package com.daqem.questlines.book.files;

import com.daqem.yamlconfig.api.node.IConfigNode;
import com.daqem.yamlconfig.api.node.IMapNode;
import com.daqem.yamlconfig.api.yaml.YamlDocument;
import com.daqem.yamlconfig.api.yaml.YamlDocumentException;
import com.daqem.yamlconfig.api.yaml.YamlOps;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Book files are JSON ({@code .json}) or YAML ({@code .yaml}, {@code .yml}); both read into the same JSON tree.
 * Writing a YAML file edits the existing document in place, so comments, key order and the formatting of unchanged
 * fields survive editor publishes.
 */
public final class BookFormat {

    private static final GsonBuilder PRETTY = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping();

    private BookFormat() {
    }

    public static boolean supported(String name) {
        return isJson(name) || isYaml(name);
    }

    public static boolean isJson(String name) {
        return name.toLowerCase(Locale.ROOT).endsWith(".json");
    }

    public static boolean isYaml(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".yaml") || lower.endsWith(".yml");
    }

    /** The file name without its extension. */
    public static String stem(String name) {
        return name.substring(0, name.lastIndexOf('.'));
    }

    /** Reads a document. YAML syntax errors include the file, line and column. */
    public static JsonObject read(String name, String text) {
        if (!isYaml(name)) {
            JsonElement element = JsonParser.parseString(text);
            if (!element.isJsonObject()) {
                throw new JsonParseException("Expected an object");
            }
            return element.getAsJsonObject();
        }
        IConfigNode root;
        try {
            root = YamlDocument.parse(name, text).root();
        } catch (YamlDocumentException e) {
            throw new JsonParseException(e.getMessage(), e);
        }
        JsonElement element = YamlOps.INSTANCE.convertTo(JsonOps.INSTANCE, root);
        if (element == null || element.isJsonNull()) {
            return new JsonObject();
        }
        if (!element.isJsonObject()) {
            throw new JsonParseException("Expected a mapping");
        }
        return element.getAsJsonObject();
    }

    /**
     * Renders a document for a file. For YAML with {@code previous} text, only changed top-level fields are replaced
     * and removed fields deleted, keeping everything else as written.
     */
    public static String write(String name, @Nullable String previous, JsonObject document) {
        if (!isYaml(name)) {
            return PRETTY.create().toJson(document) + "\n";
        }
        IConfigNode encoded = JsonOps.INSTANCE.convertTo(YamlOps.INSTANCE, document);
        if (previous == null) {
            return new YamlDocument(encoded).render();
        }
        YamlDocument doc;
        try {
            doc = YamlDocument.parse(name, previous);
            doc.mapping();
        } catch (RuntimeException e) {
            return new YamlDocument(encoded).render();
        }
        IMapNode mapping = doc.mapping();
        JsonObject old = read(name, previous);
        List<String> removed = new ArrayList<>();
        for (String key : old.keySet()) {
            if (!document.has(key)) {
                removed.add(key);
            }
        }
        removed.forEach(mapping::remove);
        IMapNode values = (IMapNode) encoded;
        boolean changed = !removed.isEmpty();
        for (String key : document.keySet()) {
            if (!document.get(key).equals(old.get(key))) {
                YamlDocument.replace(mapping, key, values.get(key));
                changed = true;
            }
        }
        // Rendering re-flows the whole document (sequence indentation, long lines), so an unchanged document keeps
        // its text exactly.
        return changed ? doc.render() : previous;
    }

    /** YAML text for a document, for the clipboard. */
    public static String yaml(JsonObject document) {
        return new YamlDocument(JsonOps.INSTANCE.convertTo(YamlOps.INSTANCE, document)).render();
    }
}
