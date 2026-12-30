package com.daqem.questlines.editor;

import com.daqem.questlines.network.ClientboundPackmakerPacket;
import com.daqem.questlines.network.ServerboundPackmakerPacket;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Bulk generation sources that need no player. Tags are not bound without a server, so tag sources resolve to
 * nothing here; recipe and chest sources and the playtest controls need a live server and are left to in-game tests.
 */
class PackmakerServerTest {

    private static ClientboundPackmakerPacket.Items tag(String value) {
        return PackmakerServer.items(null, new ServerboundPackmakerPacket.FetchItems(ServerboundPackmakerPacket.ItemSource.TAG, value, ""));
    }

    @Test
    void badIdsAreErrors() {
        assertEquals(new ClientboundPackmakerPacket.Items(List.of(), Optional.of("questlines.bulk.error.id")), tag("#Not An Id"));
    }

    @Test
    void anEmptyTagGivesNoItemsAndSaysSo() {
        assertEquals(new ClientboundPackmakerPacket.Items(List.of(), Optional.of("questlines.bulk.error.empty")), tag(" #minecraft:logs "));
        assertTrue(PackmakerServer.tag("mod:nothing").isEmpty());
    }

    @Test
    void recipeSourcesCheckTheirTypeAndFilterFirst() {
        RuntimeException type = assertThrows(RuntimeException.class, () -> PackmakerServer.recipes(null, null, "mod:no_such_type", ""));
        assertEquals("questlines.bulk.error.recipe_type", type.getMessage());
        RuntimeException filter = assertThrows(RuntimeException.class, () -> PackmakerServer.recipes(null, null, "any", ""));
        assertEquals("questlines.bulk.error.recipe_filter", filter.getMessage());
        RuntimeException badFilter = assertThrows(RuntimeException.class, () -> PackmakerServer.recipes(null, null, "", "#Bad Filter"));
        assertEquals("questlines.bulk.error.id", badFilter.getMessage());
    }
}
