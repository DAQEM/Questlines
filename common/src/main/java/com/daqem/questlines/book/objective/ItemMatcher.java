package com.daqem.questlines.book.objective;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;

/**
 * Matches an item by id ({@code minecraft:iron_ingot}) or by tag ({@code #c:ingots/iron}), optionally requiring data
 * components (see {@link ComponentMatch}).
 */
public record ItemMatcher(@Nullable Item item, @Nullable TagKey<Item> tag, ComponentMatch components) {

    public ItemMatcher(@Nullable Item item, @Nullable TagKey<Item> tag) {
        this(item, tag, ComponentMatch.NONE);
    }

    public static ItemMatcher parse(String value) {
        if (value.startsWith("#")) {
            return new ItemMatcher(null, TagKey.create(Registries.ITEM, Identifier.parse(value.substring(1))));
        }
        Identifier id = Identifier.parse(value);
        Optional<Item> item = BuiltInRegistries.ITEM.getOptional(id);
        if (item.isEmpty() || item.get() == Items.AIR) {
            throw new IllegalArgumentException("Unknown item '" + value + "'");
        }
        return new ItemMatcher(item.get(), null);
    }

    public ItemMatcher withComponents(ComponentMatch components) {
        return new ItemMatcher(item, tag, components);
    }

    public boolean matches(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        boolean sameItem = item != null ? stack.is(item) : tag != null && stack.is(tag);
        return sameItem && (components.isEmpty() || components.test(stack));
    }

    public Component name() {
        Component customName = components.customName();
        if (customName != null) {
            return customName;
        }
        if (item != null) {
            return Component.translatable(item.getDescriptionId());
        }
        return tag == null ? Component.literal("#?") : TagNames.name(tag.registry(), tag.location());
    }

    public @Nullable ItemStackTemplate icon() {
        Item iconItem = item;
        if (iconItem == null && tag != null) {
            iconItem = BuiltInRegistries.ITEM.get(tag)
                    .flatMap(set -> set.stream().findFirst())
                    .map(holder -> holder.value())
                    .orElse(null);
        }
        if (iconItem == null) {
            return null;
        }
        return components.isEmpty() ? new ItemStackTemplate(iconItem) : new ItemStackTemplate(iconItem, components.iconPatch());
    }

    /** Every item this matcher accepts (all members of a tag), capped at {@code limit}. */
    public List<ItemStackTemplate> icons(int limit) {
        if (item != null) {
            return List.of(new ItemStackTemplate(item));
        }
        if (tag == null) {
            return List.of();
        }
        return BuiltInRegistries.ITEM.get(tag)
                .map(set -> set.stream()
                        .filter(holder -> holder.value() != Items.AIR)
                        .limit(limit)
                        .map(holder -> new ItemStackTemplate(holder.value()))
                        .toList())
                .orElse(List.of());
    }

    public String serialize() {
        return item != null ? BuiltInRegistries.ITEM.getKey(item).toString() : "#" + (tag == null ? "" : tag.location());
    }
}
