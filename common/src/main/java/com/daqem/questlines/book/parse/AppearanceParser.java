package com.daqem.questlines.book.parse;

import com.daqem.questlines.book.Appearance;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import net.minecraft.resources.Identifier;
import net.minecraft.util.GsonHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Reads the look of the book and of a questline: its theme, the themes a player may pick, and the canvas background. */
final class AppearanceParser {

    private AppearanceParser() {
    }

    /**
     * Reads {@code theme}, {@code themes} (book only) and {@code background}. A theme without a namespace is one of
     * the built-in themes ({@code parchment} is {@code questlines:parchment}); a background texture without a
     * namespace belongs to the file's namespace.
     */
    static Appearance parse(Identifier file, JsonObject json, boolean book) {
        Optional<Identifier> theme = json.has("theme")
                ? FieldException.at("theme", () -> Optional.of(themeId(GsonHelper.getAsString(json, "theme"))))
                : Optional.empty();
        List<Identifier> themes = new ArrayList<>();
        if (book && json.has("themes")) {
            FieldException.run("themes", () -> {
                for (JsonElement element : GsonHelper.getAsJsonArray(json, "themes")) {
                    themes.add(themeId(GsonHelper.convertToString(element, "theme")));
                }
            });
        }
        Optional<Appearance.CanvasBackground> background = json.has("background")
                ? Optional.of(FieldException.at("background", () -> parseBackground(file, json.get("background"))))
                : Optional.empty();
        return new Appearance(theme, themes, background);
    }

    static Identifier themeId(String raw) {
        String trimmed = raw.trim();
        Identifier id = trimmed.contains(":") ? Identifier.tryParse(trimmed) : Identifier.tryBuild("questlines", trimmed);
        if (id == null) {
            throw new JsonParseException("Invalid theme id '" + raw + "'");
        }
        return id;
    }

    /** A texture path, or {@code {texture, mode, size, grid}}. */
    private static Appearance.CanvasBackground parseBackground(Identifier file, JsonElement element) {
        JsonObject json;
        if (element.isJsonPrimitive()) {
            json = new JsonObject();
            json.add("texture", element);
        } else {
            json = GsonHelper.convertToJsonObject(element, "background");
        }
        Identifier texture = backgroundTexture(file, GsonHelper.getAsString(json, "texture").trim());
        Appearance.CanvasBackground.Mode mode = Appearance.CanvasBackground.Mode.parse(GsonHelper.getAsString(json, "mode", "tile"));
        int size = GsonHelper.getAsInt(json, "size", Appearance.CanvasBackground.DEFAULT_SIZE);
        if (size < 4 || size > 1024) {
            throw new JsonParseException("Background size must be between 4 and 1024, got " + size);
        }
        return new Appearance.CanvasBackground(texture, mode, size, GsonHelper.getAsBoolean(json, "grid", false));
    }

    /** {@code gui/stars} becomes {@code <namespace>:textures/gui/stars.png}. */
    private static Identifier backgroundTexture(Identifier file, String raw) {
        Identifier texture = raw.contains(":") ? Identifier.tryParse(raw) : Identifier.tryBuild(file.getNamespace(), raw);
        if (texture == null) {
            throw new JsonParseException("Invalid background texture '" + raw + "'");
        }
        if (!texture.getPath().startsWith("textures/")) {
            texture = texture.withPrefix("textures/");
        }
        if (!texture.getPath().endsWith(".png")) {
            texture = texture.withSuffix(".png");
        }
        return texture;
    }
}
