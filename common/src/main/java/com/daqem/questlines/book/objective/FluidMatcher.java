package com.daqem.questlines.book.objective;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

/**
 * Matches a fluid by id ({@code minecraft:water}) or by tag ({@code #minecraft:lava}).
 */
public record FluidMatcher(@Nullable Fluid fluid, @Nullable TagKey<Fluid> tag) {

    public static FluidMatcher parse(String value) {
        if (value.startsWith("#")) {
            return new FluidMatcher(null, TagKey.create(Registries.FLUID, Identifier.parse(value.substring(1))));
        }
        Identifier id = Identifier.parse(value);
        Optional<Fluid> fluid = BuiltInRegistries.FLUID.getOptional(id);
        if (fluid.isEmpty() || fluid.get() == Fluids.EMPTY) {
            throw new IllegalArgumentException("Unknown fluid '" + value + "'");
        }
        return new FluidMatcher(fluid.get(), null);
    }

    public boolean matches(Fluid other) {
        if (other == Fluids.EMPTY) {
            return false;
        }
        if (fluid != null) {
            return other == fluid;
        }
        return tag != null && other.builtInRegistryHolder().is(tag);
    }

    /** The fluid's block name ("Water", "Lava"), or the tag name. */
    public Component name() {
        if (fluid != null) {
            return name(fluid);
        }
        return tag == null ? Component.literal("#?") : TagNames.name(tag.registry(), tag.location());
    }

    public static Component name(Fluid fluid) {
        Block block = fluid.defaultFluidState().createLegacyBlock().getBlock();
        if (block != Blocks.AIR) {
            return Component.translatable(block.getDescriptionId());
        }
        return Component.literal(BuiltInRegistries.FLUID.getKey(fluid).toString());
    }

    /** The fluid's bucket, or an empty bucket for tags and fluids without one. */
    public ItemStackTemplate icon() {
        Fluid iconFluid = fluid;
        if (iconFluid == null && tag != null) {
            iconFluid = BuiltInRegistries.FLUID.get(tag)
                    .flatMap(set -> set.stream().findFirst())
                    .map(holder -> holder.value())
                    .orElse(null);
        }
        if (iconFluid != null) {
            Item bucket = BuiltInRegistries.ITEM.getValue(iconFluid.getBucket());
            if (bucket != null && bucket != Items.AIR) {
                return new ItemStackTemplate(bucket);
            }
        }
        return new ItemStackTemplate(Items.BUCKET);
    }

    public String serialize() {
        return fluid != null ? BuiltInRegistries.FLUID.getKey(fluid).toString() : "#" + (tag == null ? "" : tag.location());
    }
}
