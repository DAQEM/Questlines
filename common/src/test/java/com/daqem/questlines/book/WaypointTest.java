package com.daqem.questlines.book;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WaypointTest {

    @Test
    void formatsCoordinatesSeparatedBySpaces() {
        assertEquals("10 64 -20", Waypoint.coordinates(10, 64, -20));
        assertEquals("0 -64 3000000", Waypoint.coordinates(0, -64, 3_000_000));
        assertEquals("1 2 3", new Waypoint(1, 2, 3, null, null).coordinates());
    }
}
