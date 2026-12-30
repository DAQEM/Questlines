package com.daqem.questlines.book.objective;

import net.minecraft.core.Registry;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

/**
 * Display names for tags. Uses the {@code tag.<registry>.<namespace>.<path>} keys that Fabric, NeoForge and
 * Questlines' own lang file provide, and falls back to {@code #namespace:path}.
 */
public final class TagNames {

    private TagNames() {
    }

    public static String key(ResourceKey<? extends Registry<?>> registry, Identifier tag) {
        return "tag." + registry.identifier().getPath().replace('/', '.') + "." + tag.getNamespace() + "." + tag.getPath().replace('/', '.');
    }

    public static Component name(ResourceKey<? extends Registry<?>> registry, Identifier tag) {
        return Component.translatableWithFallback(key(registry, tag), "#" + tag);
    }
}
