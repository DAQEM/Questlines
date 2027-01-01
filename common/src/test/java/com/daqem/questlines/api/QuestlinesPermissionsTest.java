package com.daqem.questlines.api;

import net.minecraft.server.permissions.PermissionLevel;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuestlinesPermissionsTest {

    @Test
    void nodesAreUniqueAndLowercase() {
        Set<String> seen = new HashSet<>();
        for (QuestlinesPermissions.Node node : QuestlinesPermissions.ALL) {
            assertTrue(seen.add(node.node()), "duplicate node " + node.node());
            assertTrue(node.node().matches("questlines\\.[a-z_]+(\\.[a-z_]+)*"), node.node());
        }
    }

    @Test
    void sharedNodeNamesStayStable() {
        // Server owners and the barrier blocks refer to these names; renaming them is a breaking change.
        assertEquals("questlines.barrier.bypass", QuestlinesPermissions.BARRIER_BYPASS.node());
        assertEquals("questlines.editor", QuestlinesPermissions.EDITOR.node());
        assertEquals("questlines.command.open", QuestlinesPermissions.OPEN.node());
    }

    @Test
    void playerNodesNeedNoOperatorLevelAndAdminNodesDo() {
        for (QuestlinesPermissions.Node node : QuestlinesPermissions.ALL) {
            boolean player = node.suffix().startsWith("party.") && !node.suffix().equals("party.admin")
                    || node == QuestlinesPermissions.OPEN || node == QuestlinesPermissions.SHARE;
            assertEquals(player, node.fallback() == PermissionLevel.ALL, node.node());
        }
    }
}
