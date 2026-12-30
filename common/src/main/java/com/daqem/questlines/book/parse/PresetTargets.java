package com.daqem.questlines.book.parse;

import com.daqem.questlines.Questlines;
import com.daqem.questlines.book.objective.EventTarget;
import com.daqem.questlines.book.objective.ItemMatcher;
import com.daqem.questlines.book.objective.Objective;
import com.daqem.questlines.book.objective.TagNames;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * The blocks, items or entities a preset objective ({@code break_block}, {@code kill_entity}, ...) is about: reads and
 * checks them, and gives their display names and icons. A target is an id or a {@code #tag}.
 */
final class PresetTargets {

    private PresetTargets() {
    }

    /** The single field ({@code block}) and the list field ({@code blocks}) together, each checked against its registry. */
    static List<String> read(JsonObject json, EventTarget target) {
        List<String> targets = new ArrayList<>();
        if (target == EventTarget.NONE) {
            return targets;
        }
        if (json.has(target.singleField)) {
            targets.add(GsonHelper.getAsString(json, target.singleField));
        }
        if (json.has(target.listField)) {
            for (JsonElement element : GsonHelper.getAsJsonArray(json, target.listField)) {
                targets.add(element.getAsString());
            }
        }
        for (String value : targets) {
            validate(target, value);
        }
        return targets;
    }

    private static void validate(EventTarget target, String value) {
        if (value.startsWith("#")) {
            Identifier.parse(value.substring(1));
            return;
        }
        Identifier id = Identifier.parse(value);
        boolean exists = switch (target) {
            case BLOCK -> BuiltInRegistries.BLOCK.containsKey(id);
            case ITEM -> BuiltInRegistries.ITEM.containsKey(id);
            case ENTITY -> BuiltInRegistries.ENTITY_TYPE.containsKey(id);
            case NONE -> true;
        };
        if (!exists) {
            throw new JsonParseException("Unknown " + target.singleField + " '" + value + "'");
        }
    }

    /** "Zombie", "Zombie or Spider", "Zombie, Skeleton or Spider", "Zombie, Skeleton or 2 others". */
    static Component names(EventTarget target, List<String> targets) {
        Component first = name(target, targets.get(0));
        return switch (targets.size()) {
            case 1 -> first;
            case 2 -> Questlines.API.translatable("objective.target.two", first, name(target, targets.get(1)));
            case 3 -> Questlines.API.translatable("objective.target.three", first, name(target, targets.get(1)), name(target, targets.get(2)));
            default -> Questlines.API.translatable("objective.target.multiple", first, name(target, targets.get(1)), targets.size() - 2);
        };
    }

    private static Component name(EventTarget target, String value) {
        if (value.startsWith("#")) {
            Identifier tag = Identifier.parse(value.substring(1));
            return switch (target) {
                case BLOCK -> TagNames.name(Registries.BLOCK, tag);
                case ITEM -> TagNames.name(Registries.ITEM, tag);
                case ENTITY -> TagNames.name(Registries.ENTITY_TYPE, tag);
                case NONE -> Component.literal(value);
            };
        }
        Identifier id = Identifier.parse(value);
        return switch (target) {
            case BLOCK -> BuiltInRegistries.BLOCK.getOptional(id).map(Block::getName).map(Component.class::cast).orElse(Component.literal(value));
            case ITEM -> ItemMatcher.parse(value).name();
            case ENTITY -> BuiltInRegistries.ENTITY_TYPE.getOptional(id).map(EntityType::getDescription).orElse(Component.literal(value));
            case NONE -> Component.literal(value);
        };
    }

    /**
     * Every icon of a multi-target or tag objective, for the quest book to cycle through: all members of item, block
     * and entity tags (blocks as their item, mobs as their spawn egg). Returns an empty list when there is only one.
     */
    static List<ItemStackTemplate> icons(EventTarget target, List<String> values) {
        Set<ItemStackTemplate> icons = new LinkedHashSet<>();
        for (String value : values) {
            if (icons.size() >= Objective.MAX_ICONS) {
                break;
            }
            if (target == EventTarget.ITEM) {
                icons.addAll(ItemMatcher.parse(value).icons(Objective.MAX_ICONS));
            } else if (value.startsWith("#")) {
                addTagIcons(target, Identifier.parse(value.substring(1)), icons);
            } else {
                ItemStackTemplate single = icon(target, value);
                if (single != null) {
                    icons.add(single);
                }
            }
        }
        List<ItemStackTemplate> list = new ArrayList<>(icons);
        if (list.size() <= 1) {
            return List.of();
        }
        return list.size() > Objective.MAX_ICONS ? List.copyOf(list.subList(0, Objective.MAX_ICONS)) : List.copyOf(list);
    }

    /** Block tag members as their item, entity tag members as their spawn egg. */
    private static void addTagIcons(EventTarget target, Identifier tagId, Set<ItemStackTemplate> icons) {
        switch (target) {
            case BLOCK -> BuiltInRegistries.BLOCK.get(TagKey.create(Registries.BLOCK, tagId))
                    .ifPresent(set -> set.stream()
                            .map(holder -> holder.value().asItem())
                            .filter(item -> item != Items.AIR)
                            .forEach(item -> icons.add(new ItemStackTemplate(item))));
            case ENTITY -> BuiltInRegistries.ENTITY_TYPE.get(TagKey.create(Registries.ENTITY_TYPE, tagId))
                    .ifPresent(set -> set.stream()
                            .map(holder -> SpawnEggItem.byId(holder.value()))
                            .flatMap(Optional::stream)
                            .forEach(egg -> icons.add(new ItemStackTemplate(egg.value()))));
            default -> {
            }
        }
    }

    /** The icon of one target; none for block and entity tags, or targets without an item form. */
    static @Nullable ItemStackTemplate icon(EventTarget target, String value) {
        if (target == EventTarget.ITEM) {
            return ItemMatcher.parse(value).icon();
        }
        if (value.startsWith("#")) {
            return null;
        }
        Identifier id = Identifier.parse(value);
        return switch (target) {
            case BLOCK -> BuiltInRegistries.BLOCK.getOptional(id)
                    .map(Block::asItem)
                    .filter(item -> item != Items.AIR)
                    .map(ItemStackTemplate::new)
                    .orElse(null);
            case ENTITY -> BuiltInRegistries.ENTITY_TYPE.getOptional(id)
                    .flatMap(SpawnEggItem::byId)
                    .map(holder -> new ItemStackTemplate(holder.value()))
                    .orElse(null);
            default -> null;
        };
    }
}
