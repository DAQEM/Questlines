package com.daqem.questlines.network;

import com.daqem.questlines.support.TestKnotServices;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link QuestlinesNetworking#init} registers every packet once, on the side that receives it, with its own codec. */
class QuestlinesNetworkingTest {

    @BeforeAll
    static void register() {
        if (TestKnotServices.SERVERBOUND.isEmpty()) {
            QuestlinesNetworking.init();
        }
    }

    @Test
    void registersEveryServerboundPacketWithItsCodec() {
        Map<CustomPacketPayload.Type<?>, ?> registered = TestKnotServices.SERVERBOUND;
        assertEquals(List.of(ServerboundEditorPacket.TYPE, ServerboundClaimPacket.TYPE, ServerboundSubmitPacket.TYPE,
                ServerboundPinPacket.TYPE, ServerboundAcceptPacket.TYPE, ServerboundAdminPacket.TYPE,
                ServerboundConfigureBlockPacket.TYPE, ServerboundPartyPacket.TYPE, ServerboundPackmakerPacket.TYPE,
                ServerboundClaimInboxPacket.TYPE), List.copyOf(registered.keySet()));
        assertSame(ServerboundEditorPacket.STREAM_CODEC, registered.get(ServerboundEditorPacket.TYPE));
        assertSame(ServerboundClaimPacket.STREAM_CODEC, registered.get(ServerboundClaimPacket.TYPE));
        assertSame(ServerboundPartyPacket.STREAM_CODEC, registered.get(ServerboundPartyPacket.TYPE));
    }

    @Test
    void registersEveryClientboundPacketWithItsCodec() {
        Map<CustomPacketPayload.Type<?>, ?> registered = TestKnotServices.CLIENTBOUND;
        assertEquals(List.of(ClientboundSyncBookPacket.TYPE, ClientboundProgressPacket.TYPE, ClientboundNotifyPacket.TYPE,
                ClientboundEditorPacket.TYPE, ClientboundOpenBookPacket.TYPE, ClientboundPartyPacket.TYPE, ClientboundCrateOpenPacket.TYPE,
                ClientboundAdminViewPacket.TYPE, ClientboundBlockScreenPacket.TYPE, ClientboundWorldBlocksPacket.TYPE,
                ClientboundPackmakerPacket.TYPE, ClientboundOpenHudEditorPacket.TYPE), List.copyOf(registered.keySet()));
        assertSame(ClientboundSyncBookPacket.STREAM_CODEC, registered.get(ClientboundSyncBookPacket.TYPE));
        assertSame(ClientboundEditorPacket.STREAM_CODEC, registered.get(ClientboundEditorPacket.TYPE));
    }

    @Test
    void packetIdsAreUniqueAcrossBothDirections() {
        Set<Object> ids = new HashSet<>();
        TestKnotServices.SERVERBOUND.keySet().forEach(type -> assertTrue(ids.add(type.id()), "Duplicate id " + type.id()));
        TestKnotServices.CLIENTBOUND.keySet().forEach(type -> assertTrue(ids.add(type.id()), "Duplicate id " + type.id()));
        ids.forEach(id -> assertEquals("questlines", ((Identifier) id).getNamespace()));
    }
}
