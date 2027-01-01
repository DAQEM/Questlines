package com.daqem.questlines.client.gui.theme;

import net.minecraft.resources.Identifier;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

/**
 * Turns theme files into {@link ThemeDefinition}s: applies parents (themes without one inherit the built-in defaults)
 * and checks that the sprites a theme names exist, so a half-finished sprite set falls back to the parent's sprites
 * instead of showing the missing texture.
 */
public final class ThemeResolver {

    private final Map<Identifier, ThemeParser.Spec> specs;
    private final Predicate<Identifier> spriteExists;
    private final BiConsumer<Identifier, String> warn;
    private final Map<Identifier, ThemeDefinition> resolved = new LinkedHashMap<>();
    private final Set<Identifier> visiting = new HashSet<>();

    private ThemeResolver(Map<Identifier, ThemeParser.Spec> specs, Predicate<Identifier> spriteExists, BiConsumer<Identifier, String> warn) {
        this.specs = specs;
        this.spriteExists = spriteExists;
        this.warn = warn;
    }

    /**
     * @param specs        parsed theme files by theme id
     * @param spriteExists whether a GUI sprite id has a texture in the loaded resource packs
     * @param warn         receives problems per theme (parse warnings included)
     */
    public static Map<Identifier, ThemeDefinition> resolve(Map<Identifier, ThemeParser.Spec> specs, Predicate<Identifier> spriteExists,
                                                           BiConsumer<Identifier, String> warn) {
        ThemeResolver resolver = new ThemeResolver(specs, spriteExists, warn);
        for (ThemeParser.Spec spec : specs.values()) {
            spec.warnings().forEach(message -> warn.accept(spec.id(), message));
        }
        for (Identifier id : specs.keySet()) {
            resolver.get(id);
        }
        return Map.copyOf(resolver.resolved);
    }

    private ThemeDefinition get(Identifier id) {
        ThemeDefinition done = resolved.get(id);
        if (done != null) {
            return done;
        }
        ThemeParser.Spec spec = specs.get(id);
        if (spec == null) {
            return ThemeDefinition.DEFAULTS;
        }
        if (!visiting.add(id)) {
            warn.accept(id, "parent chain loops back to " + id + "; using the default tokens");
            return ThemeDefinition.DEFAULTS;
        }
        ThemeDefinition parent = ThemeDefinition.DEFAULTS;
        if (spec.parent().isPresent()) {
            Identifier parentId = spec.parent().get();
            if (specs.containsKey(parentId)) {
                parent = get(parentId);
            } else {
                warn.accept(id, "unknown parent theme " + parentId + "; using the default tokens");
            }
        }
        int[] colors = parent.colors();
        boolean[] explicitColors = parent.explicitColors();
        spec.colors().forEach((token, value) -> {
            colors[token.ordinal()] = value;
            explicitColors[token.ordinal()] = true;
        });
        // Tokens nobody set follow their source token as this theme resolved it, so an editor without its own palette
        // keeps using the theme's text and gold colors.
        for (ThemeColor token : ThemeColor.values()) {
            if (token.follows != null && !explicitColors[token.ordinal()]) {
                colors[token.ordinal()] = colors[token.follows.ordinal()];
            }
        }
        int[] metrics = parent.metrics();
        spec.metrics().forEach((token, value) -> metrics[token.ordinal()] = value);
        Identifier[] sprites = parent.sprites();
        for (ThemeSprite sprite : ThemeSprite.values()) {
            Identifier explicit = spec.sprites().get(sprite);
            if (explicit != null) {
                if (spriteExists.test(explicit)) {
                    sprites[sprite.ordinal()] = explicit;
                } else {
                    warn.accept(id, "sprite " + sprite.path + " points to " + explicit + ", which does not exist; using the parent's");
                }
                continue;
            }
            if (spec.spritePrefix().isPresent()) {
                Identifier prefixed = spec.spritePrefix().get().withSuffix("/" + sprite.path);
                if (spriteExists.test(prefixed)) {
                    sprites[sprite.ordinal()] = prefixed;
                }
            }
        }
        ThemeDefinition definition = new ThemeDefinition(id, spec.name(), colors, explicitColors, sprites, metrics);
        visiting.remove(id);
        resolved.put(id, definition);
        return definition;
    }
}
