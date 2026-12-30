package com.daqem.questlines.book.objective;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStackTemplate;
import org.jetbrains.annotations.Nullable;

/**
 * Properties shared by every objective type.
 */
public record ObjectiveProperties(
        String id,
        int count,
        boolean optional,
        boolean hiddenUntilPrevious,
        @Nullable Component title,
        @Nullable ItemStackTemplate icon
) {
    public ObjectiveProperties(String id, int count, boolean optional, @Nullable Component title, @Nullable ItemStackTemplate icon) {
        this(id, count, optional, false, title, icon);
    }
}
