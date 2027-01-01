package com.daqem.questlines.test.command;

import eu.pb4.placeholders.api.PlaceholderResult;
import eu.pb4.placeholders.api.Placeholders;
import eu.pb4.placeholders.api.ServerPlaceholderContext;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

/** Resolves a Text Placeholder API placeholder for tests. Only loaded when the placeholder mod is installed. */
final class PlaceholderProbe {

    private PlaceholderProbe() {
    }

    static String resolve(ServerPlayer player, Identifier id, @Nullable String argument) {
        PlaceholderResult result = Placeholders.parseServerPlaceholder(id, argument, ServerPlaceholderContext.of(player));
        return result.isValid() ? "value=" + result.component().getString() : "invalid=" + result.component().getString();
    }
}
