package com.daqem.questlines.client.gui.theme;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Reads a theme file, {@code assets/<ns>/questlines/themes/<name>.json}:
 * <pre>{@code
 * {
 *   "name": "Space",                        // shown when the lang key questlines.theme.<ns>.<name> is missing
 *   "parent": "questlines:dark",            // tokens not set here come from this theme; a bare name is a built-in theme
 *   "sprites": "mypack:theme/space",        // sprite prefix, or {"prefix": "...", "book/frame": "mypack:other"}
 *   "colors": { "text_dark": "#E0E0FF", "states": { "locked": { "ring": "#808080" } },
 *               "editor": { "panel": "#22242C", "text": "#E4E5EC", "accent": "#E0B65A", "selection": "#5AA2E2" } },
 *   "metrics": { "edge_width": 3, "grid": 0 }
 * }
 * }</pre>
 * Problems never fail the theme: a bad value is reported as a warning and the inherited value is kept.
 */
public final class ThemeParser {

    private ThemeParser() {
    }

    /** A theme file as written, before inheritance. */
    public record Spec(Identifier id, @Nullable String name, Optional<Identifier> parent, Optional<Identifier> spritePrefix,
                       Map<ThemeSprite, Identifier> sprites, Map<ThemeColor, Integer> colors, Map<ThemeMetric, Integer> metrics,
                       List<String> warnings) {
    }

    public static Spec parse(Identifier id, JsonObject json) {
        List<String> warnings = new ArrayList<>();
        String name = json.has("name") && json.get("name").isJsonPrimitive() ? json.get("name").getAsString() : null;
        Optional<Identifier> parent = Optional.empty();
        if (json.has("parent")) {
            Identifier parsed = id(json.get("parent"), "questlines");
            if (parsed == null) {
                warnings.add("parent: not a theme id: " + json.get("parent"));
            } else if (parsed.equals(id)) {
                warnings.add("parent: a theme cannot be its own parent");
            } else {
                parent = Optional.of(parsed);
            }
        }

        Optional<Identifier> prefix = Optional.empty();
        Map<ThemeSprite, Identifier> sprites = new EnumMap<>(ThemeSprite.class);
        if (json.has("sprites")) {
            JsonElement element = json.get("sprites");
            if (element.isJsonPrimitive()) {
                prefix = Optional.ofNullable(id(element, id.getNamespace()));
                if (prefix.isEmpty()) {
                    warnings.add("sprites: not a sprite prefix: " + element);
                }
            } else if (element.isJsonObject()) {
                for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
                    Identifier value = id(entry.getValue(), id.getNamespace());
                    if (value == null) {
                        warnings.add("sprites." + entry.getKey() + ": not a sprite id: " + entry.getValue());
                    } else if (entry.getKey().equals("prefix")) {
                        prefix = Optional.of(value);
                    } else {
                        ThemeSprite sprite = ThemeSprite.byPath(entry.getKey());
                        if (sprite == null) {
                            warnings.add("sprites: unknown sprite '" + entry.getKey() + "'");
                        } else {
                            sprites.put(sprite, value);
                        }
                    }
                }
            } else {
                warnings.add("sprites: expected a prefix or an object");
            }
        }

        Map<ThemeColor, Integer> colors = new EnumMap<>(ThemeColor.class);
        if (json.has("colors")) {
            if (json.get("colors").isJsonObject()) {
                readColors(json.getAsJsonObject("colors"), "", colors, warnings);
            } else {
                warnings.add("colors: expected an object");
            }
        }

        Map<ThemeMetric, Integer> metrics = new EnumMap<>(ThemeMetric.class);
        if (json.has("metrics")) {
            if (json.get("metrics").isJsonObject()) {
                for (Map.Entry<String, JsonElement> entry : json.getAsJsonObject("metrics").entrySet()) {
                    ThemeMetric metric = ThemeMetric.byKey(entry.getKey());
                    if (metric == null) {
                        warnings.add("metrics: unknown metric '" + entry.getKey() + "'");
                        continue;
                    }
                    Integer value = metric(entry.getValue());
                    if (value == null) {
                        warnings.add("metrics." + entry.getKey() + ": expected a number or true/false");
                    } else if (value < metric.min || value > metric.max) {
                        warnings.add("metrics." + entry.getKey() + ": " + value + " is outside " + metric.min + ".." + metric.max);
                        metrics.put(metric, Math.clamp(value, metric.min, metric.max));
                    } else {
                        metrics.put(metric, value);
                    }
                }
            } else {
                warnings.add("metrics: expected an object");
            }
        }
        return new Spec(id, name, parent, prefix, sprites, colors, metrics, List.copyOf(warnings));
    }

    private static void readColors(JsonObject json, String path, Map<ThemeColor, Integer> colors, List<String> warnings) {
        for (Map.Entry<String, JsonElement> entry : json.entrySet()) {
            String key = path.isEmpty() ? entry.getKey() : path + "." + entry.getKey();
            if (entry.getValue().isJsonObject()) {
                readColors(entry.getValue().getAsJsonObject(), key, colors, warnings);
                continue;
            }
            ThemeColor token = ThemeColor.byKey(key);
            if (token == null) {
                warnings.add("colors: unknown color '" + key + "'");
                continue;
            }
            Integer color = color(entry.getValue());
            if (color == null) {
                warnings.add("colors." + key + ": expected #RRGGBB or #AARRGGBB, got " + entry.getValue());
            } else {
                colors.put(token, color);
            }
        }
    }

    /**
     * {@code "#RRGGBB"} (opaque), {@code "#AARRGGBB"}, the same with {@code 0x}, or a number (opaque when it has no
     * alpha byte). Returns null for anything else.
     */
    public static @Nullable Integer color(JsonElement element) {
        if (!element.isJsonPrimitive()) {
            return null;
        }
        JsonPrimitive primitive = element.getAsJsonPrimitive();
        if (primitive.isNumber()) {
            long value = primitive.getAsLong();
            if (value < 0 || value > 0xFFFFFFFFL) {
                return null;
            }
            return value <= 0xFFFFFF ? (int) (value | 0xFF000000L) : (int) value;
        }
        String text = primitive.getAsString().trim().toLowerCase(Locale.ROOT);
        if (text.startsWith("#")) {
            text = text.substring(1);
        } else if (text.startsWith("0x")) {
            text = text.substring(2);
        } else {
            return null;
        }
        if (text.length() == 3) {
            text = "" + text.charAt(0) + text.charAt(0) + text.charAt(1) + text.charAt(1) + text.charAt(2) + text.charAt(2);
        }
        if (text.length() != 6 && text.length() != 8 || !text.chars().allMatch(c -> Character.digit(c, 16) >= 0)) {
            return null;
        }
        long value = Long.parseLong(text, 16);
        return text.length() == 6 ? (int) (value | 0xFF000000L) : (int) value;
    }

    private static @Nullable Integer metric(JsonElement element) {
        if (!element.isJsonPrimitive()) {
            return null;
        }
        JsonPrimitive primitive = element.getAsJsonPrimitive();
        if (primitive.isBoolean()) {
            return primitive.getAsBoolean() ? 1 : 0;
        }
        if (primitive.isNumber()) {
            return (int) Math.round(primitive.getAsDouble());
        }
        return null;
    }

    /** A theme or sprite id; a bare path belongs to {@code namespace}. */
    static @Nullable Identifier id(JsonElement element, String namespace) {
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            return null;
        }
        String raw = element.getAsString().trim();
        return raw.contains(":") ? Identifier.tryParse(raw) : Identifier.tryBuild(namespace, raw);
    }
}
