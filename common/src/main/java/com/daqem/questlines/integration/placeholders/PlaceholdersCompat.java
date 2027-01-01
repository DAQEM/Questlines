package com.daqem.questlines.integration.placeholders;

import com.daqem.knot.api.platform.Platform;
import com.daqem.questlines.Questlines;

/**
 * Optional Text Placeholder API integration ({@code placeholder-api} on Fabric, its NeoForge port
 * {@code placeholder_api_neoforge}). Both ship the same {@code eu.pb4.placeholders.api} package, so one bridge serves
 * both loaders. Never loads placeholder classes unless one of the mods is installed.
 *
 * <p>Placeholders, all for the player in context:
 * <ul>
 *     <li>{@code %questlines:completed%}, {@code %questlines:total%}, {@code %questlines:percent%}</li>
 *     <li>{@code %questlines:questline_completed <questline>%}, {@code %questlines:questline_total <questline>%},
 *     {@code %questlines:questline_percent <questline>%}</li>
 *     <li>{@code %questlines:tracked%} (quest title) and {@code %questlines:tracked_progress%} ({@code done/total})</li>
 *     <li>{@code %questlines:claimable%}: completed quests with unclaimed rewards</li>
 * </ul>
 */
public final class PlaceholdersCompat {

    public static final String FABRIC_MOD_ID = "placeholder-api";
    public static final String NEOFORGE_MOD_ID = "placeholder_api_neoforge";

    private PlaceholdersCompat() {
    }

    public static boolean isLoaded() {
        return Platform.INFO.isModLoaded(FABRIC_MOD_ID) || Platform.INFO.isModLoaded(NEOFORGE_MOD_ID);
    }

    public static void init() {
        if (!isLoaded()) {
            return;
        }
        try {
            PlaceholdersBridge.register();
            Questlines.API.LOGGER.info("Registered Questlines placeholders with Text Placeholder API");
        } catch (LinkageError | RuntimeException e) {
            Questlines.API.LOGGER.warn("Could not register Questlines placeholders", e);
        }
    }
}
