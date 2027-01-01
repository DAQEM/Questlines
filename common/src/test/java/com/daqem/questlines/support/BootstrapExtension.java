package com.daqem.questlines.support;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

/**
 * Bootstraps the vanilla registries before every test class. Registered automatically (see
 * {@code junit-platform.properties}) because many classes, such as {@code PlayerQuestData}'s codec, touch registries in
 * their static initializers: whichever test class loads them first would otherwise poison the JVM for the others.
 */
public final class BootstrapExtension implements BeforeAllCallback {

    @Override
    public void beforeAll(ExtensionContext context) {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }
}
