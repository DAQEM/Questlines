package com.daqem.questlines.team;

import com.daqem.questlines.api.TeamProvider;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class OfflineTeamTest {

    private static final NameAndId PLAYER = new NameAndId(UUID.fromString("00000000-0000-0000-0000-00000000000a"), "Alex");

    /** A provider that answers offline lookups with {@code lookup}. */
    private static TeamProvider answering(TeamProvider.Lookup lookup) {
        return new TeamProvider() {
            @Override
            public @Nullable String team(ServerPlayer player) {
                return null;
            }

            @Override
            public Lookup offlineTeam(MinecraftServer server, NameAndId player) {
                return lookup;
            }
        };
    }

    /** A provider written before offline lookups existed: only the online method. */
    private static final TeamProvider ONLINE_ONLY = player -> "x";

    private static Teams.OfflineTeam lookup(String mode, List<Map.Entry<String, TeamProvider>> providers) {
        return Teams.offlineTeam(mode, providers, null, PLAYER);
    }

    @Test
    void autoUsesTheFirstProviderWithATeam() {
        var result = lookup("auto", List.of(
                Map.entry("party", answering(TeamProvider.Lookup.NO_TEAM)),
                Map.entry("scoreboard", answering(TeamProvider.Lookup.of("red")))));
        assertTrue(result.known());
        assertEquals("scoreboard:red", result.team());
    }

    @Test
    void autoWithoutAnyTeamIsKnownNoTeam() {
        var result = lookup("auto", List.of(Map.entry("party", answering(TeamProvider.Lookup.NO_TEAM))));
        assertEquals(Teams.OfflineTeam.NO_TEAM, result);
    }

    @Test
    void aProviderThatCannotTellBeforeATeamMakesTheAnswerUnknown() {
        var result = lookup("auto", List.of(
                Map.entry("party", answering(TeamProvider.Lookup.NO_TEAM)),
                Map.entry("legacy", ONLINE_ONLY),
                Map.entry("scoreboard", answering(TeamProvider.Lookup.of("red")))));
        assertFalse(result.known());
        assertEquals("legacy", result.unknownProvider());
    }

    @Test
    void aTeamFoundBeforeAProviderThatCannotTellIsKnown() {
        var result = lookup("auto", List.of(
                Map.entry("party", answering(TeamProvider.Lookup.of("p1"))),
                Map.entry("legacy", ONLINE_ONLY)));
        assertEquals("party:p1", result.team());
    }

    @Test
    void namedModeOnlyAsksThatProvider() {
        var providers = List.of(
                Map.entry("party", answering(TeamProvider.Lookup.of("p1"))),
                Map.<String, TeamProvider>entry("legacy", ONLINE_ONLY));
        assertEquals("party:p1", lookup("party", providers).team());
        assertFalse(lookup("legacy", providers).known());
        assertEquals(Teams.OfflineTeam.NO_TEAM, lookup("none", providers));
        assertEquals(Teams.OfflineTeam.NO_TEAM, lookup("missing", providers));
    }

    @Test
    void aFailingProviderCountsAsUnknown() {
        TeamProvider broken = new TeamProvider() {
            @Override
            public @Nullable String team(ServerPlayer player) {
                return null;
            }

            @Override
            public Lookup offlineTeam(MinecraftServer server, NameAndId player) {
                throw new IllegalStateException("boom");
            }
        };
        var result = lookup("auto", List.of(Map.entry("broken", broken)));
        assertFalse(result.known());
        assertEquals("broken", result.unknownProvider());
    }
}
