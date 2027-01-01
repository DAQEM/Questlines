package com.daqem.questlines.test.fabric;

import com.daqem.questlines.test.TestMod;
import me.lucko.fabric.api.permissions.v0.PermissionCheckEvent;
import net.fabricmc.fabric.api.util.TriState;
import net.minecraft.server.level.ServerPlayer;

/**
 * Fabric-only test hooks: answers fabric-permissions-api checks from {@link TestMod#PERMISSIONS}, so scenarios can
 * grant or deny single Questlines nodes with {@code /questlines_test permission}.
 */
public final class TestModFabric {

    private TestModFabric() {
    }

    public static void init() {
        PermissionCheckEvent.EVENT.register((source, node) -> {
            if (source.getEntity() instanceof ServerPlayer player) {
                Boolean decision = TestMod.permission(player.getUUID(), node);
                if (decision != null) {
                    return TriState.of(decision);
                }
            }
            return TriState.DEFAULT;
        });
    }
}
