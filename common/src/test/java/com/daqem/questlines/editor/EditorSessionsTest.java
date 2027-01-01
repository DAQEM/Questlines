package com.daqem.questlines.editor;

import com.daqem.questlines.network.ClientboundEditorPacket;
import com.daqem.questlines.network.ServerboundEditorPacket;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class EditorSessionsTest {

    private static final UUID ALEX = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID SAM = UUID.fromString("00000000-0000-0000-0000-00000000000b");
    private static final Identifier Q1 = Identifier.parse("pack:line/q1");
    private static final Identifier Q2 = Identifier.parse("pack:line/q2");

    private final EditorSessions sessions = new EditorSessions();

    private static final Identifier LINE = Identifier.parse("pack:line");

    private static ServerboundEditorPacket.Select select(Identifier... quests) {
        return new ServerboundEditorPacket.Select(Optional.empty(), List.of(quests));
    }

    @Test
    void openingTwiceKeepsTheSessionWithANewSerial() {
        assertTrue(sessions.isEmpty());
        EditorSessions.Session first = sessions.open(ALEX, "Alex");
        int serial = first.serial;
        EditorSessions.Session again = sessions.open(ALEX, "Alex");
        assertSame(first, again);
        assertTrue(again.serial > serial);
        assertTrue(sessions.contains(ALEX));
        assertSame(first, sessions.get(ALEX));
        assertNull(sessions.get(SAM));
        assertEquals(List.of(ALEX), sessions.ids());
    }

    @Test
    void everyEditorGetsAFreeColour() {
        Set<Integer> colors = new HashSet<>();
        for (int i = 0; i < 8; i++) {
            colors.add(sessions.open(new UUID(0, i), "e" + i).color);
        }
        assertEquals(8, colors.size(), "the first eight editors all differ");
        int freed = sessions.get(new UUID(0, 3)).color;
        sessions.remove(new UUID(0, 3));
        assertEquals(freed, sessions.open(new UUID(1, 0), "late").color, "a freed colour is reused");
    }

    @Test
    void selectingHoldsFreeQuests() {
        EditorSessions.Session alex = sessions.open(ALEX, "Alex");
        EditorSessions.Session sam = sessions.open(SAM, "Sam");
        sessions.select(alex, new ServerboundEditorPacket.Select(Optional.of(LINE), List.of(Q1)));
        sessions.select(sam, select(Q1, Q2));
        assertEquals(Optional.of(LINE), alex.questline);
        assertEquals(Optional.empty(), sam.questline);
        assertEquals("editors=Alex|Sam| locks=Alex:pack:line/q1|Sam:pack:line/q2|", sessions.describe());
        assertEquals(Set.of(Q1), sessions.heldByOthers(SAM, List.of(Q1, Q2)));
        assertEquals(Set.of(), sessions.heldByOthers(ALEX, List.of(Q1)));
        assertEquals("Alex", sessions.holderName(Q1));
        assertEquals("?", sessions.holderName(Identifier.parse("pack:line/free")));
    }

    @Test
    void takingOverReportsWhoLostWhat() {
        EditorSessions.Session alex = sessions.open(ALEX, "Alex");
        EditorSessions.Session sam = sessions.open(SAM, "Sam");
        sessions.select(alex, select(Q1));
        Map<UUID, List<String>> lost = sessions.takeOver(sam, List.of(Q1, Q2));
        assertEquals(Map.of(ALEX, List.of("pack:line/q1")), lost);
        assertEquals("Sam", sessions.holderName(Q1));
        assertEquals("Sam", sessions.holderName(Q2));
    }

    @Test
    void removingAnEditorPassesItsLocksOn() {
        EditorSessions.Session alex = sessions.open(ALEX, "Alex");
        EditorSessions.Session sam = sessions.open(SAM, "Sam");
        sessions.select(alex, select(Q1));
        sessions.select(sam, select(Q1));
        assertTrue(sessions.remove(ALEX));
        assertFalse(sessions.remove(ALEX), "already gone");
        assertEquals("Sam", sessions.holderName(Q1));
        assertEquals(List.of(SAM), sessions.ids());
        sessions.clear();
        assertTrue(sessions.isEmpty());
        assertEquals("editors= locks=", sessions.describe());
    }

    @Test
    void presenceListsEditorsAndLocks() {
        EditorSessions.Session alex = sessions.open(ALEX, "Alex");
        sessions.select(alex, new ServerboundEditorPacket.Select(Optional.of(LINE), List.of(Q1)));
        assertEquals(new ClientboundEditorPacket.Presence(
                List.of(new ClientboundEditorPacket.Editor(ALEX, "Alex", alex.color, Optional.of(LINE), List.of(Q1))),
                Map.of(Q1, ALEX)), sessions.presence());
    }
}
