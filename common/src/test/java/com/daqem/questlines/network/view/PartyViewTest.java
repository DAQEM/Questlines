package com.daqem.questlines.network.view;

import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.daqem.questlines.support.TestBuffers.roundTrip;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PartyViewTest {

    private static final PartyView.Change CHANGE = new PartyView.Change(Component.literal("Team goal"),
            Component.literal("40%"), Component.literal("Completed"));

    private static PartyView inParty() {
        UUID owner = UUID.randomUUID();
        return new PartyView(true, "party:" + owner,
                List.of(new PartyView.Member(owner, "Alex", true, true), new PartyView.Member(UUID.randomUUID(), "Steve", false, false)),
                List.of(new PartyView.Member(UUID.randomUUID(), "Sam", false, true)),
                Optional.empty(), List.of(CHANGE), "highest", "personal", Optional.of(Component.literal("Joined the party")));
    }

    @Test
    void aPartyRoundTripsWithMembersAndALeavePreview() {
        PartyView view = inParty();
        PartyView decoded = roundTrip(PartyView.STREAM_CODEC, view);
        assertEquals(view, decoded);
        assertTrue(decoded.inParty());
        assertTrue(decoded.members().getFirst().owner());
        assertFalse(decoded.members().get(1).online());
    }

    @Test
    void anOpenInviteRoundTripsWithItsJoinPreview() {
        PartyView.Invite invite = new PartyView.Invite("Alex", 3, List.of(CHANGE, CHANGE));
        PartyView view = new PartyView(false, "", List.of(), List.of(), Optional.of(invite), List.of(), "team", "copy",
                Optional.empty());
        PartyView decoded = roundTrip(PartyView.STREAM_CODEC, view);
        assertEquals(view, decoded);
        assertFalse(decoded.inParty(), "Without members the player is not in a party");
        assertEquals(invite, roundTrip(PartyView.Invite.STREAM_CODEC, invite));
    }

    @Test
    void membersAndChangesRoundTripOnTheirOwn() {
        PartyView.Member member = new PartyView.Member(UUID.randomUUID(), "Alex", false, true);
        assertEquals(member, roundTrip(PartyView.Member.STREAM_CODEC, member));
        assertEquals(CHANGE, roundTrip(PartyView.Change.STREAM_CODEC, CHANGE));
    }
}
