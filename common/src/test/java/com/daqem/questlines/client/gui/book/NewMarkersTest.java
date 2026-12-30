package com.daqem.questlines.client.gui.book;

import com.daqem.questlines.client.data.ClientQuestData;
import com.daqem.questlines.client.data.SeenTracker;
import com.daqem.questlines.network.view.QuestProgressView;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.network.view.QuestlineView;
import com.daqem.questlines.progress.QuestState;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static com.daqem.questlines.client.gui.book.BookFixtures.id;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NewMarkersTest {

    private final QuestlineView line = BookFixtures.line("line", 0);
    private final QuestlineView quiet = BookFixtures.line("quiet", 1);
    private final QuestView available = BookFixtures.quest("available", line.id(), 0, 0);
    private final QuestView claimable = BookFixtures.quest("claimable", line.id(), 1, 0);
    private final QuestView locked = BookFixtures.quest("locked", line.id(), 2, 0);
    private final QuestView claimed = BookFixtures.quest("claimed", quiet.id(), 0, 0);

    @BeforeEach
    void setUp() {
        SeenTracker.reset();
        BookFixtures.setBook(List.of(line, quiet), List.of(available, claimable, locked, claimed), List.of(
                new QuestProgressView(available.id(), QuestState.AVAILABLE, Map.of(), false),
                new QuestProgressView(claimable.id(), QuestState.COMPLETED, Map.of(), false),
                new QuestProgressView(claimed.id(), QuestState.CLAIMED, Map.of(), false)));
    }

    @AfterEach
    void tearDown() {
        SeenTracker.reset();
        ClientQuestData.clear();
    }

    @Test
    void unlockedAndClaimableQuestsStartNew() {
        assertTrue(NewMarkers.isNew(available.id()));
        assertTrue(NewMarkers.isNew(claimable.id()));
        assertFalse(NewMarkers.isNew(locked.id()));
        assertFalse(NewMarkers.isNew(claimed.id()));
        assertFalse(NewMarkers.isNew(id("unknown")));
    }

    @Test
    void markSeenClearsTheDotOfThatQuestOnly() {
        NewMarkers.markSeen(available);
        assertFalse(NewMarkers.isNew(available.id()));
        assertTrue(NewMarkers.isNew(claimable.id()));
        NewMarkers.markSeen(null);
        assertTrue(NewMarkers.isNew(claimable.id()));
    }

    @Test
    void questlinesWithNewQuestsCarryASidebarDot() {
        assertTrue(NewMarkers.hasUnviewed(line.id()));
        assertFalse(NewMarkers.hasUnviewed(quiet.id()), "nothing new there");
        assertFalse(NewMarkers.hasUnviewed(id("unknown")));
    }

    @Test
    void viewedQuestsDropTheSidebarDotButKeepTheirOwnUntilTheBookCloses() {
        NewMarkers.viewed(List.of(available.id(), id("unknown")));
        assertTrue(NewMarkers.hasUnviewed(line.id()), "claimable was not on screen yet");

        NewMarkers.viewed(List.of(claimable.id()));
        assertFalse(NewMarkers.hasUnviewed(line.id()));
        assertTrue(NewMarkers.isNew(available.id()), "the node keeps its dot during this visit");

        SeenTracker.commitAndSave();
        assertFalse(NewMarkers.isNew(available.id()));
        assertFalse(NewMarkers.isNew(claimable.id()));
    }
}
