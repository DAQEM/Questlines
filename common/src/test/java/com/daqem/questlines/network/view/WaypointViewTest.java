package com.daqem.questlines.network.view;

import com.daqem.questlines.book.Waypoint;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static com.daqem.questlines.support.TestBuffers.roundTrip;
import static org.junit.jupiter.api.Assertions.assertEquals;

class WaypointViewTest {

    @Test
    void copiesAWaypoint() {
        Identifier nether = Identifier.parse("minecraft:the_nether");
        WaypointView named = WaypointView.of(new Waypoint(10, 64, -20, nether, Component.literal("Fortress")));
        assertEquals(new WaypointView(Optional.of(Component.literal("Fortress")), 10, 64, -20, Optional.of(nether)), named);

        WaypointView anywhere = WaypointView.of(new Waypoint(1, 2, 3, null, null));
        assertEquals(Optional.empty(), anywhere.name());
        assertEquals(Optional.empty(), anywhere.dimension(), "Valid in any dimension");
    }

    @Test
    void formatsCoordinatesForTeleportCommands() {
        assertEquals("10 64 -20", new WaypointView(Optional.empty(), 10, 64, -20, Optional.empty()).coordinates());
    }

    @Test
    void measuresDistanceFromTheBlockCentre() {
        WaypointView view = new WaypointView(Optional.empty(), 0, 64, 0, Optional.empty());
        assertEquals(0, view.distanceTo(0.5, 64, 0.5));
        assertEquals(5, view.distanceTo(3.5, 64, 4.5), "A 3-4-5 triangle");
        assertEquals(10, view.distanceTo(0.5, 54, 0.5), "Height counts too");
        assertEquals(1, view.distanceTo(1.2, 64, 0.5), "Rounded to whole blocks");
    }

    @Test
    void roundTripsWithAndWithoutOptionalParts() {
        WaypointView full = new WaypointView(Optional.of(Component.literal("Base")), -100, -64, 3_000_000,
                Optional.of(Identifier.parse("minecraft:overworld")));
        assertEquals(full, roundTrip(WaypointView.STREAM_CODEC, full));
        WaypointView bare = new WaypointView(Optional.empty(), 0, 0, 0, Optional.empty());
        assertEquals(bare, roundTrip(WaypointView.STREAM_CODEC, bare));
    }
}
