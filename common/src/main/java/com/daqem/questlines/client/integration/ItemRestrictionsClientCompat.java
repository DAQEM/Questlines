package com.daqem.questlines.client.integration;

import com.daqem.knot.api.platform.Platform;
import com.daqem.questlines.Questlines;
import com.daqem.questlines.integration.itemrestrictions.ItemRestrictionsCompat;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Safe client entry point for the optional ItemRestrictions tooltip opener and "unlocks items" queries.
 */
public final class ItemRestrictionsClientCompat {

    private static boolean active;

    private ItemRestrictionsClientCompat() {
    }

    public static void init() {
        if (!Platform.INFO.isModLoaded(ItemRestrictionsCompat.MOD_ID)) {
            return;
        }
        try {
            ItemRestrictionsClientBridge.init();
            active = true;
        } catch (LinkageError | RuntimeException e) {
            Questlines.API.LOGGER.warn("Failed to initialize optional ItemRestrictions client integration", e);
        }
    }

    /** Returns items whose visible ItemRestrictions rules are unlocked by completing {@code questId}. */
    public static List<ItemStack> unlockedItemsForQuest(Identifier questId) {
        if (!active) {
            return List.of();
        }
        try {
            return ItemRestrictionsClientBridge.unlockedItemsForQuest(questId);
        } catch (LinkageError | RuntimeException e) {
            Questlines.API.LOGGER.warn("Failed to query unlocked items for quest {}", questId, e);
            return List.of();
        }
    }
}
