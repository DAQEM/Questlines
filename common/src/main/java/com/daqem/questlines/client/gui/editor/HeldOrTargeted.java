package com.daqem.questlines.client.gui.editor;

import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;

/**
 * The "hold" and "look at" shortcuts of the inspector's pickers: the id of the held item or bucket fluid, the
 * targeted block or entity, or the current dimension.
 */
final class HeldOrTargeted {

    private HeldOrTargeted() {
    }

    /** The id for a picker kind from what the player holds or looks at, or null. */
    static @Nullable String of(String kind) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            return null;
        }
        return switch (kind) {
            case "item", "icon" -> heldItem(minecraft);
            case "block" -> targetedBlock(minecraft);
            case "entity" -> targetedEntity(minecraft);
            case "fluid" -> heldFluid(minecraft);
            case "dimension" -> minecraft.level == null ? null : minecraft.level.dimension().identifier().toString();
            default -> null;
        };
    }

    private static @Nullable String heldItem(Minecraft minecraft) {
        ItemStack stack = minecraft.player.getMainHandItem();
        return stack.isEmpty() ? null : BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    private static @Nullable String targetedBlock(Minecraft minecraft) {
        HitResult hit = minecraft.hitResult;
        if (hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK && minecraft.level != null) {
            return BuiltInRegistries.BLOCK.getKey(minecraft.level.getBlockState(block.getBlockPos()).getBlock()).toString();
        }
        return null;
    }

    private static @Nullable String targetedEntity(Minecraft minecraft) {
        if (minecraft.hitResult instanceof EntityHitResult entity) {
            return BuiltInRegistries.ENTITY_TYPE.getKey(entity.getEntity().getType()).toString();
        }
        return null;
    }

    private static @Nullable String heldFluid(Minecraft minecraft) {
        ItemStack stack = minecraft.player.getMainHandItem();
        if (stack.getItem() instanceof BucketItem bucket && bucket.getContent() != Fluids.EMPTY) {
            return BuiltInRegistries.FLUID.getKey(bucket.getContent()).toString();
        }
        return null;
    }
}
