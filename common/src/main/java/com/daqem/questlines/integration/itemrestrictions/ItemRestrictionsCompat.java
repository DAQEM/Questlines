package com.daqem.questlines.integration.itemrestrictions;

import com.daqem.knot.api.platform.Platform;
import com.daqem.questlines.Questlines;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/**
 * Safe entry point for the optional ItemRestrictions integration. Never loads ItemRestrictions classes unless the mod
 * is installed.
 */
public final class ItemRestrictionsCompat {

    public static final String MOD_ID = "itemrestrictions";
    public static final Identifier QUEST_UNLOCK_KIND = Questlines.API.getId("quest");

    private static boolean active;

    private ItemRestrictionsCompat() {
    }

    public static void init() {
        if (!Platform.INFO.isModLoaded(MOD_ID)) {
            return;
        }
        try {
            ItemRestrictionsBridge.init();
            active = true;
        } catch (LinkageError | RuntimeException e) {
            Questlines.API.LOGGER.warn("Failed to initialize optional ItemRestrictions integration", e);
        }
    }

    /** Re-syncs visible item restrictions to {@code player} after their quest visibility changes. */
    public static void syncTo(ServerPlayer player) {
        if (!active) {
            return;
        }
        try {
            ItemRestrictionsBridge.syncTo(player);
        } catch (LinkageError | RuntimeException e) {
            Questlines.API.LOGGER.warn("Failed to sync ItemRestrictions visibility for {}", player.getName().getString(), e);
        }
    }
}
