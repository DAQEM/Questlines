package com.daqem.questlines.integration.jobsplus;

import com.daqem.knot.api.platform.Platform;
import com.daqem.questlines.Questlines;

import java.util.List;

/**
 * Safe entry point for optional Jobs+ editor suggestions. Never loads Jobs+ classes unless the mod is installed.
 */
public final class JobsPlusCompat {

    public static final String MOD_ID = "jobsplus";

    private JobsPlusCompat() {
    }

    public static boolean isLoaded() {
        return Platform.INFO.isModLoaded(MOD_ID);
    }

    public static List<String> jobIds() {
        if (!isLoaded()) {
            return List.of();
        }
        try {
            return JobsPlusBridge.jobIds();
        } catch (LinkageError | RuntimeException e) {
            Questlines.API.LOGGER.warn("Failed to list Jobs+ job identifiers", e);
            return List.of();
        }
    }

    public static List<String> powerupIds() {
        if (!isLoaded()) {
            return List.of();
        }
        try {
            return JobsPlusBridge.powerupIds();
        } catch (LinkageError | RuntimeException e) {
            Questlines.API.LOGGER.warn("Failed to list Jobs+ powerup identifiers", e);
            return List.of();
        }
    }
}
