package com.daqem.questlines.book;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStackTemplate;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * One canvas of quests.
 *
 * @param id          the questline id, derived from its folder (for example {@code mypack:getting_started})
 * @param title       display title
 * @param description description lines shown in the sidebar tooltip
 * @param icon        sidebar icon, or null to use the first quest's icon
 * @param order       sort order in the sidebar, lower first
 * @param category    optional category id from {@code book.json}
 * @param focus       optional quest id to center the canvas on when first opened
 * @param defaults    default values for quests in this questline
 * @param appearance  theme and canvas background of this questline, see {@link Appearance}
 */
public record Questline(
        Identifier id,
        Component title,
        List<Component> description,
        @Nullable ItemStackTemplate icon,
        int order,
        @Nullable Identifier category,
        @Nullable Identifier focus,
        QuestDefaults defaults,
        Appearance appearance
) {
    public Questline(Identifier id, Component title, List<Component> description, @Nullable ItemStackTemplate icon,
                     int order, QuestDefaults defaults) {
        this(id, title, description, icon, order, null, null, defaults, Appearance.NONE);
    }

    public Questline(Identifier id, Component title, List<Component> description, @Nullable ItemStackTemplate icon,
                     int order, @Nullable Identifier category, @Nullable Identifier focus, QuestDefaults defaults) {
        this(id, title, description, icon, order, category, focus, defaults, Appearance.NONE);
    }
}
