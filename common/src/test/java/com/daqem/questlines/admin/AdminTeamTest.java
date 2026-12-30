package com.daqem.questlines.admin;

import com.daqem.questlines.network.ClientboundAdminViewPacket.TeamStatus;
import com.daqem.questlines.progress.PlayerQuestData;
import com.daqem.questlines.team.Teams;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AdminTeamTest {

    private static final Teams.OfflineTeam UNKNOWN = new Teams.OfflineTeam(false, null, "opac");

    private static Teams.OfflineTeam live(String team) {
        return new Teams.OfflineTeam(true, team, null);
    }

    @Test
    void recordedTeamMatchingTheProviderIsLinked() {
        AdminViews.TeamInfo info = AdminViews.offlineTeam("party:abc", live("party:abc"));
        assertEquals("party:abc", info.team());
        assertEquals(TeamStatus.LINKED, info.status());
    }

    @Test
    void noRecordedTeamAndNoLiveTeamIsNone() {
        assertEquals(TeamStatus.NONE, AdminViews.offlineTeam(PlayerQuestData.NO_TEAM, Teams.OfflineTeam.NO_TEAM).status());
        assertEquals(TeamStatus.NONE, AdminViews.offlineTeam(null, Teams.OfflineTeam.NO_TEAM).status());
        assertNull(AdminViews.offlineTeam(null, Teams.OfflineTeam.NO_TEAM).team());
    }

    @Test
    void aTeamChangeWhileOfflineShowsTheLinkedTeamAndNamesTheNewOne() {
        AdminViews.TeamInfo info = AdminViews.offlineTeam("party:old", live("party:new"));
        assertEquals("party:old", info.team(), "Progress stays linked to the recorded team until they log in");
        assertEquals(TeamStatus.MOVED, info.status());
        assertEquals("party:new", info.detail());
        AdminViews.TeamInfo left = AdminViews.offlineTeam("party:old", Teams.OfflineTeam.NO_TEAM);
        assertEquals(TeamStatus.MOVED, left.status());
        assertEquals("", left.detail());
        AdminViews.TeamInfo joined = AdminViews.offlineTeam(PlayerQuestData.NO_TEAM, live("party:new"));
        assertNull(joined.team());
        assertEquals(TeamStatus.MOVED, joined.status());
    }

    @Test
    void aProviderThatCannotTellKeepsTheRecordedTeamAndSaysSo() {
        AdminViews.TeamInfo info = AdminViews.offlineTeam("custom:t1", UNKNOWN);
        assertEquals("custom:t1", info.team());
        assertEquals(TeamStatus.LAST_KNOWN, info.status());
        assertEquals("opac", info.detail());
        assertEquals(TeamStatus.NONE, AdminViews.offlineTeam(PlayerQuestData.NO_TEAM, UNKNOWN).status());
    }

    @Test
    void neverCheckedAndUnknownIsReportedNotGuessed() {
        AdminViews.TeamInfo info = AdminViews.offlineTeam(null, UNKNOWN);
        assertNull(info.team());
        assertEquals(TeamStatus.UNKNOWN, info.status());
        assertEquals("opac", info.detail());
        assertEquals(TeamStatus.LINKED, AdminViews.offlineTeam(null, live("party:x")).status());
    }
}
