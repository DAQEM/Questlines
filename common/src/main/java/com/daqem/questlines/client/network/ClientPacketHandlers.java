package com.daqem.questlines.client.network;

import com.daqem.knot.networking.ClientboundContext;
import com.daqem.questlines.block.BarrierAccess;
import com.daqem.questlines.client.data.ClientAdminView;
import com.daqem.questlines.client.data.ClientQuestData;
import com.daqem.questlines.client.gui.QuestlinesScreens;
import com.daqem.questlines.client.gui.block.WorldBlockScreens;
import com.daqem.questlines.client.gui.crate.CrateScreen;
import com.daqem.questlines.client.gui.editor.EditorResponses;
import com.daqem.questlines.client.gui.packmaker.PackmakerClient;
import com.daqem.questlines.client.gui.party.PartyScreen;
import com.daqem.questlines.network.ClientboundAdminViewPacket;
import com.daqem.questlines.network.ClientboundBlockScreenPacket;
import com.daqem.questlines.network.ClientboundCrateOpenPacket;
import com.daqem.questlines.network.ClientboundEditorPacket;
import com.daqem.questlines.network.ClientboundNotifyPacket;
import com.daqem.questlines.network.ClientboundOpenBookPacket;
import com.daqem.questlines.network.ClientboundOpenHudEditorPacket;
import com.daqem.questlines.network.ClientboundPackmakerPacket;
import com.daqem.questlines.network.ClientboundPartyPacket;
import com.daqem.questlines.network.ClientboundProgressPacket;
import com.daqem.questlines.network.ClientboundSyncBookPacket;
import com.daqem.questlines.network.ClientboundWorldBlocksPacket;


public final class ClientPacketHandlers {

    private ClientPacketHandlers() {
    }

    public static void handleEditor(ClientboundEditorPacket packet, ClientboundContext context) {
        EditorResponses.receive(packet);
    }

    public static void handlePackmaker(ClientboundPackmakerPacket packet, ClientboundContext context) {
        PackmakerClient.receive(packet.response());
    }

    public static void handleSyncBook(ClientboundSyncBookPacket packet, ClientboundContext context) {
        // The server sends the full book again when the admin view closes.
        if (!ClientAdminView.active()) {
            ClientQuestData.setBook(packet.book());
        }
    }

    public static void handleProgress(ClientboundProgressPacket packet, ClientboundContext context) {
        if (!ClientAdminView.active()) {
            ClientQuestData.updateProgress(packet.progress());
        }
    }

    public static void handleAdminView(ClientboundAdminViewPacket packet, ClientboundContext context) {
        ClientAdminView.apply(packet);
        QuestlinesScreens.openBook(packet.focus().orElse(null));
    }

    public static void handleNotify(ClientboundNotifyPacket packet, ClientboundContext context) {
        QuestlinesScreens.notify(packet);
    }

    public static void handleOpenBook(ClientboundOpenBookPacket packet, ClientboundContext context) {
        QuestlinesScreens.openBook(packet.quest().orElse(null));
    }

    public static void handleOpenHudEditor(ClientboundOpenHudEditorPacket packet, ClientboundContext context) {
        QuestlinesScreens.openHudEditor();
    }

    public static void handleBlockScreen(ClientboundBlockScreenPacket packet, ClientboundContext context) {
        WorldBlockScreens.handle(packet);
    }

    public static void handleWorldBlocks(ClientboundWorldBlocksPacket packet, ClientboundContext context) {
        BarrierAccess.setClient(packet);
    }

    public static void handleCrateOpen(ClientboundCrateOpenPacket packet, ClientboundContext context) {
        CrateScreen.open(packet.title(), packet.options(), packet.rolled());
    }

    public static void handleParty(ClientboundPartyPacket packet, ClientboundContext context) {
        PartyScreen.receive(packet.view(), packet.open());
    }
}
