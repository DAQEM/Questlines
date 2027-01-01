package com.daqem.questlines.network;

import com.daqem.knot.Knot;
import com.daqem.questlines.client.network.ClientPacketHandlers;

public final class QuestlinesNetworking {

    private QuestlinesNetworking() {
    }

    public static void init() {
        Knot.NETWORKING.registerServerbound(ServerboundEditorPacket.TYPE, ServerboundEditorPacket.STREAM_CODEC, () -> ServerboundEditorPacket::handle);
        Knot.NETWORKING.registerServerbound(ServerboundClaimPacket.TYPE, ServerboundClaimPacket.STREAM_CODEC, () -> ServerboundClaimPacket::handle);
        Knot.NETWORKING.registerServerbound(ServerboundSubmitPacket.TYPE, ServerboundSubmitPacket.STREAM_CODEC, () -> ServerboundSubmitPacket::handle);
        Knot.NETWORKING.registerServerbound(ServerboundPinPacket.TYPE, ServerboundPinPacket.STREAM_CODEC, () -> ServerboundPinPacket::handle);
        Knot.NETWORKING.registerServerbound(ServerboundAcceptPacket.TYPE, ServerboundAcceptPacket.STREAM_CODEC, () -> ServerboundAcceptPacket::handle);
        Knot.NETWORKING.registerServerbound(ServerboundAdminPacket.TYPE, ServerboundAdminPacket.STREAM_CODEC, () -> ServerboundAdminPacket::handle);
        Knot.NETWORKING.registerServerbound(ServerboundConfigureBlockPacket.TYPE, ServerboundConfigureBlockPacket.STREAM_CODEC, () -> ServerboundConfigureBlockPacket::handle);
        Knot.NETWORKING.registerServerbound(ServerboundPartyPacket.TYPE, ServerboundPartyPacket.STREAM_CODEC, () -> ServerboundPartyPacket::handle);
        Knot.NETWORKING.registerServerbound(ServerboundPackmakerPacket.TYPE, ServerboundPackmakerPacket.STREAM_CODEC, () -> ServerboundPackmakerPacket::handle);
        Knot.NETWORKING.registerServerbound(ServerboundClaimInboxPacket.TYPE, ServerboundClaimInboxPacket.STREAM_CODEC, () -> ServerboundClaimInboxPacket::handle);

        Knot.NETWORKING.registerClientbound(ClientboundSyncBookPacket.TYPE, ClientboundSyncBookPacket.STREAM_CODEC, () -> ClientPacketHandlers::handleSyncBook);
        Knot.NETWORKING.registerClientbound(ClientboundProgressPacket.TYPE, ClientboundProgressPacket.STREAM_CODEC, () -> ClientPacketHandlers::handleProgress);
        Knot.NETWORKING.registerClientbound(ClientboundNotifyPacket.TYPE, ClientboundNotifyPacket.STREAM_CODEC, () -> ClientPacketHandlers::handleNotify);
        Knot.NETWORKING.registerClientbound(ClientboundEditorPacket.TYPE, ClientboundEditorPacket.STREAM_CODEC, () -> ClientPacketHandlers::handleEditor);
        Knot.NETWORKING.registerClientbound(ClientboundOpenBookPacket.TYPE, ClientboundOpenBookPacket.STREAM_CODEC, () -> ClientPacketHandlers::handleOpenBook);
        Knot.NETWORKING.registerClientbound(ClientboundPartyPacket.TYPE, ClientboundPartyPacket.STREAM_CODEC, () -> ClientPacketHandlers::handleParty);
        Knot.NETWORKING.registerClientbound(ClientboundCrateOpenPacket.TYPE, ClientboundCrateOpenPacket.STREAM_CODEC, () -> ClientPacketHandlers::handleCrateOpen);
        Knot.NETWORKING.registerClientbound(ClientboundAdminViewPacket.TYPE, ClientboundAdminViewPacket.STREAM_CODEC, () -> ClientPacketHandlers::handleAdminView);
        Knot.NETWORKING.registerClientbound(ClientboundBlockScreenPacket.TYPE, ClientboundBlockScreenPacket.STREAM_CODEC, () -> ClientPacketHandlers::handleBlockScreen);
        Knot.NETWORKING.registerClientbound(ClientboundWorldBlocksPacket.TYPE, ClientboundWorldBlocksPacket.STREAM_CODEC, () -> ClientPacketHandlers::handleWorldBlocks);
        Knot.NETWORKING.registerClientbound(ClientboundPackmakerPacket.TYPE, ClientboundPackmakerPacket.STREAM_CODEC, () -> ClientPacketHandlers::handlePackmaker);
        Knot.NETWORKING.registerClientbound(ClientboundOpenHudEditorPacket.TYPE, ClientboundOpenHudEditorPacket.STREAM_CODEC, () -> ClientPacketHandlers::handleOpenHudEditor);
    }
}
