package com.daqem.questlines.support;

import com.daqem.knot.api.platform.KnotEnvironment;
import com.daqem.knot.api.platform.KnotPlatform;
import com.daqem.knot.api.platform.ModInfo;
import com.daqem.knot.api.platform.PlatformInfo;

import java.io.InputStream;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Stand-in for the loader's platform info in unit tests: no other mods are loaded and the game folder is the test
 * working directory ({@code common/build/test-run}). Loaded through
 * {@code META-INF/services/com.daqem.knot.api.platform.PlatformInfo} in the test resources.
 */
public final class TestPlatformInfo implements PlatformInfo {

    @Override
    public KnotPlatform getPlatform() {
        return KnotPlatform.FABRIC;
    }

    @Override
    public boolean isModLoaded(String modId) {
        return false;
    }

    @Override
    public Optional<ModInfo> getMod(String modId) {
        return Optional.empty();
    }

    @Override
    public Collection<ModInfo> getAllMods() {
        return List.of();
    }

    @Override
    public KnotEnvironment getEnvironment() {
        return KnotEnvironment.DEDICATED_SERVER;
    }

    @Override
    public boolean isDevelopmentEnvironment() {
        return true;
    }

    @Override
    public Path getConfigFolder() {
        return getGameFolder().resolve("config");
    }

    @Override
    public Path getGameFolder() {
        return Path.of("").toAbsolutePath();
    }

    @Override
    public Path getModsFolder() {
        return getGameFolder().resolve("mods");
    }

    @Override
    public InputStream openResource(String path) {
        return null;
    }
}
