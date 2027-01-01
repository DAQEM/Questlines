package com.daqem.questlines.importer.ftb;

import com.daqem.questlines.importer.ImportOptions;
import com.daqem.questlines.importer.ImportResult;
import com.daqem.questlines.importer.ProgressImport;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class FtbProgressTest {

    private static final UUID ALICE = UUID.fromString("0f3a0b1c-2d3e-4f50-6172-8394a5b6c7d8");

    @TempDir
    Path temp;

    private static Path fixture(String path) throws Exception {
        return Path.of(Objects.requireNonNull(FtbProgressTest.class.getResource("/ftbquests/" + path)).toURI());
    }

    private static ImportResult book() throws Exception {
        return new FtbQuestsImporter().convert(fixture("quests"), new ImportOptions("ftbquests"));
    }

    private static Identifier quest(String path) {
        return Identifier.fromNamespaceAndPath("ftbquests", path);
    }

    @Test
    void mapsCompletedQuestsTaskProgressAndClaims() throws Exception {
        ProgressImport progress = new FtbQuestsImporter().convertProgress(fixture("world/ftbquests"), book().ids());
        Map<Identifier, ProgressImport.QuestRecord> alice = progress.players().get(ALICE);
        assertNotNull(alice);

        ProgressImport.QuestRecord tree = alice.get(quest("getting_started/punch_a_tree"));
        assertEquals(1735000000000L, tree.completedAt());
        assertEquals(4, tree.counts().get("oak_log"));
        assertEquals(1, tree.completions());
        assertTrue(tree.claimed(), "both rewards were claimed");

        ProgressImport.QuestRecord zombie = alice.get(quest("getting_started/zombie_trouble"));
        assertTrue(zombie.completedAt() > 0);
        assertFalse(zombie.claimed(), "its command reward was never claimed");

        // Unfinished tasks keep their progress, clamped below the goal.
        assertEquals(6, alice.get(quest("the_nether/build_a_portal")).counts().get("obsidian"));
        assertEquals(15, alice.get(quest("getting_started/water_works")).counts().get("cobblestone"));
        assertEquals(0, alice.get(quest("getting_started/water_works")).completedAt());
        assertEquals(100, alice.get(quest("getting_started/water_works")).counts().get("lava"), "fluid progress in millibuckets");

        assertNull(alice.get(quest("getting_started/lucky_draw")), "no progress, no record");
        assertTrue(progress.report().entries().stream().anyMatch(entry -> entry.what().equals("unknown ids")));
    }

    @Test
    void teamMembersAndTeamRewardsShareProgress() throws Exception {
        UUID team = UUID.fromString("11111111-2222-3333-4444-555555555555");
        UUID bob = UUID.fromString("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee");
        Path world = temp.resolve("world");
        Files.createDirectories(world.resolve("ftbquests"));
        Files.createDirectories(world.resolve("ftbteams/party"));
        Files.writeString(world.resolve("ftbquests/" + team + ".snbt"), """
                {
                	uuid: "11111111222233334444555555555555"
                	completed: { "1D0C3A5B7E9F2041": 5L, "2A00000000000001": 5L }
                	claimed_rewards: {
                		"00000000000000000000000000000000:6A00000000000001": 6L
                		"00000000000000000000000000000000:6A00000000000002": 6L
                	}
                	completion_count: { "1D0C3A5B7E9F2041": 3 }
                }
                """);
        Files.writeString(world.resolve("ftbteams/party/" + team + ".snbt"), """
                {
                	ranks: { "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee": "owner" }
                }
                """);
        ProgressImport progress = new FtbQuestsImporter().convertProgress(world.resolve("ftbquests"), book().ids());
        ProgressImport.QuestRecord bobTree = progress.players().get(bob).get(quest("getting_started/punch_a_tree"));
        assertNotNull(bobTree);
        assertTrue(bobTree.claimed(), "team rewards count for every member");
        assertEquals(3, bobTree.completions());
    }

    @Test
    void uuidsInBothForms() {
        assertEquals(ALICE, FtbProgress.uuid("0f3a0b1c2d3e4f5061728394a5b6c7d8"));
        assertEquals(ALICE, FtbProgress.uuid("0f3a0b1c-2d3e-4f50-6172-8394a5b6c7d8"));
        assertNull(FtbProgress.uuid("not-a-uuid"));
    }
}
