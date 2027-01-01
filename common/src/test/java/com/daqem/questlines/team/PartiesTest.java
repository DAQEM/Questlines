package com.daqem.questlines.team;

import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * {@link Parties}' party records and team ids. Creating, joining and leaving parties keeps them in world data and
 * needs a running server.
 */
class PartiesTest {

    @Test
    void aPartysTeamIdIsItsUuid() {
        UUID id = UUID.fromString("0b2f1c1e-6a3e-4c55-9b3a-7f0d3e9a1c42");
        Parties.Party party = new Parties.Party(id, id, List.of(id));
        assertEquals("party:0b2f1c1e-6a3e-4c55-9b3a-7f0d3e9a1c42", Parties.teamId(party));
    }

    @Test
    void membersAreCopiedAndImmutable() {
        UUID owner = UUID.randomUUID();
        List<UUID> members = new ArrayList<>(List.of(owner));
        Parties.Party party = new Parties.Party(owner, owner, members);
        members.add(UUID.randomUUID());
        assertEquals(List.of(owner), party.members());
        assertThrows(UnsupportedOperationException.class, () -> party.members().add(UUID.randomUUID()));
    }

    @Test
    void partiesSaveWithTheirOwnerAndMembersInOrder() {
        UUID id = UUID.randomUUID();
        UUID newOwner = UUID.randomUUID();
        UUID member = UUID.randomUUID();
        Parties.Party party = new Parties.Party(id, newOwner, List.of(newOwner, member));
        Parties.Party loaded = Parties.Party.CODEC.parse(JsonOps.INSTANCE,
                Parties.Party.CODEC.encodeStart(JsonOps.INSTANCE, party).getOrThrow()).getOrThrow();
        assertEquals(party, loaded);
        assertEquals(newOwner, loaded.owner(), "The owner may differ from the creator whose UUID names the party");
    }
}
