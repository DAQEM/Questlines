package com.daqem.questlines.book;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * A named group of questlines in the quest book sidebar, defined in {@code book.json}.
 */
public record Category(
        Identifier id,
        Component title,
        int order,
        boolean collapsedByDefault
) {
}
