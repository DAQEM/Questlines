package com.daqem.questlines.network;

import com.daqem.questlines.book.Appearance;
import com.daqem.questlines.network.view.BookView;
import com.daqem.questlines.network.view.ContributorView;
import com.daqem.questlines.network.view.PartyView;
import com.daqem.questlines.network.view.QuestProgressView;
import com.daqem.questlines.network.view.RewardView;
import com.daqem.questlines.progress.QuestState;
import io.netty.handler.codec.DecoderException;
import io.netty.handler.codec.EncoderException;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static com.daqem.questlines.support.TestBuffers.buffer;
import static com.daqem.questlines.support.TestBuffers.roundTrip;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Round trips of every Questlines packet through its stream codec, plus the codecs' limits and fallbacks. Each test
 * names the packet record it covers.
 */
class PacketCodecsTest {

    private static final Identifier QUEST = Identifier.parse("pack:line/quest");
    private static final Optional<ItemStackTemplate> ICON = Optional.of(new ItemStackTemplate(Items.BOOK));

    private static <T extends CustomPacketPayload> void assertRoundTrip(StreamCodec<RegistryFriendlyByteBuf, T> codec, T packet,
                                                                        String path) {
        assertEquals(packet, roundTrip(codec, packet));
        assertEquals(Identifier.fromNamespaceAndPath("questlines", path), packet.type().id());
    }

    private static BookView book() {
        return new BookView(Optional.of(Component.literal("Book")), List.of(), List.of(), List.of(),
                List.of(new QuestProgressView(QUEST, QuestState.ACTIVE, Map.of("logs", 3), true)),
                List.of(new ItemStackTemplate(Items.EMERALD, 5)), Appearance.NONE);
    }

    // ---------------------------------------------------------------- clientbound

    @Test
    void clientboundAdminViewPacket() {
        ClientboundAdminViewPacket.State state = new ClientboundAdminViewPacket.State("uuid", "Alex", true, List.of(QUEST),
                false, true, "party:1", ClientboundAdminViewPacket.TeamStatus.MOVED, "moved from party:0");
        assertRoundTrip(ClientboundAdminViewPacket.STREAM_CODEC, new ClientboundAdminViewPacket(state, Optional.of(QUEST), book()), "admin_view");
        assertRoundTrip(ClientboundAdminViewPacket.STREAM_CODEC, new ClientboundAdminViewPacket(state, Optional.empty(), BookView.EMPTY), "admin_view");
    }

    @Test
    void clientboundAdminViewPacketStateLocks() {
        ClientboundAdminViewPacket.State some = new ClientboundAdminViewPacket.State("t", "l", false, List.of(QUEST),
                false, false, "", ClientboundAdminViewPacket.TeamStatus.NONE, "");
        assertTrue(some.isLocked(QUEST));
        assertFalse(some.isLocked(Identifier.parse("pack:other")));
        ClientboundAdminViewPacket.State all = new ClientboundAdminViewPacket.State("t", "l", false, List.of(),
                true, false, "", ClientboundAdminViewPacket.TeamStatus.NONE, "");
        assertTrue(all.isLocked(Identifier.parse("pack:other")), "Progress locked as a whole locks every quest");
    }

    @Test
    void clientboundAdminViewPacketTeamStatusRejectsUnknownValues() {
        RegistryFriendlyByteBuf buf = buffer();
        buf.writeVarInt(99);
        assertThrows(DecoderException.class, () -> ClientboundAdminViewPacket.TeamStatus.STREAM_CODEC.decode(buf));
    }

    @Test
    void clientboundBlockScreenPacket() {
        for (ClientboundBlockScreenPacket.Action action : ClientboundBlockScreenPacket.Action.values()) {
            assertRoundTrip(ClientboundBlockScreenPacket.STREAM_CODEC,
                    new ClientboundBlockScreenPacket(action, new BlockPos(1, -60, 3), Optional.of(QUEST)), "block_screen");
        }
        assertRoundTrip(ClientboundBlockScreenPacket.STREAM_CODEC,
                new ClientboundBlockScreenPacket(ClientboundBlockScreenPacket.Action.CONFIGURE, BlockPos.ZERO, Optional.empty()), "block_screen");
    }

    @Test
    void clientboundBlockScreenPacketRejectsUnknownActions() {
        RegistryFriendlyByteBuf buf = buffer();
        buf.writeVarInt(4);
        BlockPos.STREAM_CODEC.encode(buf, BlockPos.ZERO);
        buf.writeBoolean(false);
        assertThrows(DecoderException.class, () -> ClientboundBlockScreenPacket.STREAM_CODEC.decode(buf));
    }

    @Test
    void clientboundCrateOpenPacket() {
        List<RewardView.Option> options = List.of(
                new RewardView.Option(Component.literal("Diamonds"), ICON, 3, 0.25F, Optional.of(new ItemStackTemplate(Items.DIAMOND, 3))),
                new RewardView.Option(Component.literal("Secret"), Optional.empty(), 1, -1F, Optional.empty()));
        assertRoundTrip(ClientboundCrateOpenPacket.STREAM_CODEC, new ClientboundCrateOpenPacket(Component.literal("Crate"), options, 1), "crate_open");
    }

    @Test
    void clientboundNotifyPacket() {
        for (ClientboundNotifyPacket.Kind kind : ClientboundNotifyPacket.Kind.values()) {
            assertRoundTrip(ClientboundNotifyPacket.STREAM_CODEC,
                    new ClientboundNotifyPacket(QUEST, kind, Component.literal("Quest"), ICON, Optional.of(Component.literal("Header"))), "notify");
        }
        ClientboundNotifyPacket plain = new ClientboundNotifyPacket(QUEST, ClientboundNotifyPacket.Kind.UNLOCKED, Component.literal("Quest"), Optional.empty());
        assertEquals(Optional.empty(), plain.header(), "The short constructor has no header");
        assertRoundTrip(ClientboundNotifyPacket.STREAM_CODEC, plain, "notify");
    }

    @Test
    void clientboundOpenBookPacket() {
        assertRoundTrip(ClientboundOpenBookPacket.STREAM_CODEC, new ClientboundOpenBookPacket(Optional.of(QUEST)), "open_book");
        assertRoundTrip(ClientboundOpenBookPacket.STREAM_CODEC, new ClientboundOpenBookPacket(Optional.empty()), "open_book");
    }

    @Test
    void clientboundOpenHudEditorPacketIsEmpty() {
        RegistryFriendlyByteBuf buf = buffer();
        ClientboundOpenHudEditorPacket.STREAM_CODEC.encode(buf, ClientboundOpenHudEditorPacket.INSTANCE);
        assertEquals(0, buf.readableBytes());
        assertSame(ClientboundOpenHudEditorPacket.INSTANCE, ClientboundOpenHudEditorPacket.STREAM_CODEC.decode(buf));
        assertEquals(Identifier.parse("questlines:open_hud_editor"), ClientboundOpenHudEditorPacket.INSTANCE.type().id());
    }

    @Test
    void clientboundPackmakerPacket() {
        List<ClientboundPackmakerPacket.Response> responses = List.of(
                new ClientboundPackmakerPacket.PlaytestState(true),
                new ClientboundPackmakerPacket.Stats(false, Map.of(QUEST, new ClientboundPackmakerPacket.QuestStat(4, 3, 5, 0.75, 1200.5, 3))),
                new ClientboundPackmakerPacket.Items(List.of(new ClientboundPackmakerPacket.ItemCount(QUEST, 64)), Optional.empty()),
                new ClientboundPackmakerPacket.Items(List.of(), Optional.of("questlines.bulk.error.empty")),
                new ClientboundPackmakerPacket.Failed("questlines.editor.denied"));
        assertEquals(ClientboundPackmakerPacket.Kind.values().length, responses.stream().map(ClientboundPackmakerPacket.Response::kind).distinct().count(),
                "Every response type is covered");
        for (ClientboundPackmakerPacket.Response response : responses) {
            assertRoundTrip(ClientboundPackmakerPacket.STREAM_CODEC, new ClientboundPackmakerPacket(response), "packmaker_response");
        }
    }

    @Test
    void clientboundPartyPacket() {
        PartyView view = new PartyView(true, "", List.of(new PartyView.Member(UUID.randomUUID(), "Alex", true, true)), List.of(),
                Optional.empty(), List.of(), "highest", "personal", Optional.empty());
        assertRoundTrip(ClientboundPartyPacket.STREAM_CODEC, new ClientboundPartyPacket(view, true), "party");
        assertRoundTrip(ClientboundPartyPacket.STREAM_CODEC, new ClientboundPartyPacket(view, false), "party");
    }

    @Test
    void clientboundProgressPacket() {
        QuestProgressView timed = new QuestProgressView(QUEST, QuestState.FAILED, Map.of("logs", 2, "stone", 0), false,
                123_456L, 789L, 4, List.of(new ContributorView(1, "Alex", 10, true)));
        QuestProgressView plain = new QuestProgressView(Identifier.parse("pack:line/other"), QuestState.CLAIMED, Map.of(), true);
        assertRoundTrip(ClientboundProgressPacket.STREAM_CODEC, new ClientboundProgressPacket(List.of(timed, plain)), "progress");
        assertRoundTrip(ClientboundProgressPacket.STREAM_CODEC, new ClientboundProgressPacket(List.of()), "progress");
    }

    @Test
    void clientboundSyncBookPacket() {
        assertRoundTrip(ClientboundSyncBookPacket.STREAM_CODEC, new ClientboundSyncBookPacket(book()), "sync_book");
        assertRoundTrip(ClientboundSyncBookPacket.STREAM_CODEC, new ClientboundSyncBookPacket(BookView.EMPTY), "sync_book");
    }

    @Test
    void clientboundWorldBlocksPacket() {
        assertRoundTrip(ClientboundWorldBlocksPacket.STREAM_CODEC,
                new ClientboundWorldBlocksPacket(0b10110, true, List.of("pack:line/a", "pack:line/b")), "world_blocks");
        assertThrows(EncoderException.class, () -> ClientboundWorldBlocksPacket.STREAM_CODEC.encode(buffer(),
                new ClientboundWorldBlocksPacket(0, false, List.of("x".repeat(257)))), "Entries are at most 256 characters");
    }

    @Test
    void clientboundEditorPacket() {
        UUID you = UUID.randomUUID();
        ClientboundEditorPacket.Opened opened = new ClientboundEditorPacket.Opened(you, 3, "{\"files\":{}}");
        List<ClientboundEditorPacket.Response> responses = List.of(
                new ClientboundEditorPacket.Access(true),
                opened,
                new ClientboundEditorPacket.Reset(opened),
                new ClientboundEditorPacket.Problems("[]"),
                new ClientboundEditorPacket.Changes("Alex", "{\"pack:a\":null}"),
                new ClientboundEditorPacket.Rejected("{\"pack:a\":null}", Map.of(QUEST, "Sam")),
                new ClientboundEditorPacket.Presence(List.of(
                        new ClientboundEditorPacket.Editor(you, "Alex", 0xFF4FC3F7, Optional.of(Identifier.parse("pack:line")), List.of(QUEST)),
                        new ClientboundEditorPacket.Editor(UUID.randomUUID(), "Sam", 0xFF81C784, Optional.empty(), List.of())),
                        Map.of(QUEST, you)),
                new ClientboundEditorPacket.Conflicts("[]"),
                new ClientboundEditorPacket.Templates("[{\"name\":\"starter\"}]"),
                ClientboundEditorPacket.Notice.of("questlines.editor.notice.template_saved", "Starter"),
                ClientboundEditorPacket.Failed.of("questlines.editor.error.failed", "Invalid template name x"),
                new ClientboundEditorPacket.Published("2026-01-01_12-00-00"),
                new ClientboundEditorPacket.Closed(),
                new ClientboundEditorPacket.Stale(),
                new ClientboundEditorPacket.Busy(),
                new ClientboundEditorPacket.Denied());
        assertEquals(ClientboundEditorPacket.Kind.values().length, responses.stream().map(ClientboundEditorPacket.Response::kind).distinct().count(),
                "Every response type is covered");
        for (ClientboundEditorPacket.Response response : responses) {
            assertRoundTrip(ClientboundEditorPacket.STREAM_CODEC, new ClientboundEditorPacket("token-1", response), "editor_response");
        }
        assertThrows(EncoderException.class, () -> ClientboundEditorPacket.STREAM_CODEC.encode(buffer(),
                new ClientboundEditorPacket("t".repeat(41), new ClientboundEditorPacket.Busy())), "Tokens are at most 40 characters");
    }

    @Test
    void clientboundEditorPacketJsonIsWhatTheSizeCheckMeasures() {
        ClientboundEditorPacket.Opened opened = new ClientboundEditorPacket.Opened(UUID.randomUUID(), 1, "{\"files\":{}}");
        assertEquals(opened.draft(), opened.json());
        assertEquals(opened.draft(), new ClientboundEditorPacket.Reset(opened).json());
        assertEquals("", new ClientboundEditorPacket.Access(true).json(), "Small responses carry no JSON");
    }

    @Test
    void clientboundEditorPacketMessagesAreTranslationKeys() {
        Component failed = ClientboundEditorPacket.Failed.of("questlines.editor.error.failed", "boom").text();
        assertEquals(new TranslatableContents("questlines.editor.error.failed", null, new Object[]{"boom"}), failed.getContents());
        Component notice = ClientboundEditorPacket.Notice.of("questlines.editor.notice.published", "Alex").text();
        assertEquals(new TranslatableContents("questlines.editor.notice.published", null, new Object[]{"Alex"}), notice.getContents());
    }

    // ---------------------------------------------------------------- serverbound

    @Test
    void serverboundEditorPacket() {
        List<ServerboundEditorPacket.Request> requests = List.of(
                new ServerboundEditorPacket.Open(),
                new ServerboundEditorPacket.Close(7),
                new ServerboundEditorPacket.Changes("{\"pack:a\":{\"title\":\"A\"}}"),
                new ServerboundEditorPacket.Validate(),
                new ServerboundEditorPacket.Publish(),
                new ServerboundEditorPacket.Discard(),
                new ServerboundEditorPacket.Select(Optional.of(Identifier.parse("pack:line")), List.of(QUEST)),
                new ServerboundEditorPacket.Select(Optional.empty(), List.of()),
                new ServerboundEditorPacket.TakeOver(List.of(QUEST)),
                new ServerboundEditorPacket.Resolve(QUEST, true),
                new ServerboundEditorPacket.ListTemplates(),
                new ServerboundEditorPacket.SaveTemplate("starter", "{\"quests\":[]}"),
                new ServerboundEditorPacket.DeleteTemplate("starter"));
        assertEquals(ServerboundEditorPacket.Kind.values().length, requests.stream().map(ServerboundEditorPacket.Request::kind).distinct().count(),
                "Every request type is covered");
        for (ServerboundEditorPacket.Request request : requests) {
            assertRoundTrip(ServerboundEditorPacket.STREAM_CODEC, new ServerboundEditorPacket("abc", request), "editor_request");
        }
    }

    @Test
    void serverboundEditorPacketRejectsUnknownRequests() {
        RegistryFriendlyByteBuf buf = buffer();
        buf.writeUtf("abc");
        buf.writeVarInt(ServerboundEditorPacket.Kind.values().length);
        assertThrows(DecoderException.class, () -> ServerboundEditorPacket.STREAM_CODEC.decode(buf));
    }

    @Test
    void serverboundAcceptPacket() {
        assertRoundTrip(ServerboundAcceptPacket.STREAM_CODEC, new ServerboundAcceptPacket(QUEST), "accept");
    }

    @Test
    void serverboundAdminPacket() {
        for (ServerboundAdminPacket.Action action : ServerboundAdminPacket.Action.values()) {
            assertRoundTrip(ServerboundAdminPacket.STREAM_CODEC, new ServerboundAdminPacket("Alex", action, Optional.of(QUEST)), "admin");
        }
        assertRoundTrip(ServerboundAdminPacket.STREAM_CODEC,
                new ServerboundAdminPacket("team:party:1", ServerboundAdminPacket.Action.REFRESH, Optional.empty()), "admin");
    }

    @Test
    void serverboundClaimInboxPacketIsEmpty() {
        RegistryFriendlyByteBuf buf = buffer();
        ServerboundClaimInboxPacket.STREAM_CODEC.encode(buf, ServerboundClaimInboxPacket.INSTANCE);
        assertEquals(0, buf.readableBytes());
        assertSame(ServerboundClaimInboxPacket.INSTANCE, ServerboundClaimInboxPacket.STREAM_CODEC.decode(buf));
        assertEquals(Identifier.parse("questlines:claim_inbox"), ServerboundClaimInboxPacket.INSTANCE.type().id());
    }

    @Test
    void serverboundClaimPacket() {
        Map<Integer, Integer> choices = new HashMap<>(Map.of(0, 2, 3, 1));
        assertRoundTrip(ServerboundClaimPacket.STREAM_CODEC, new ServerboundClaimPacket(Optional.of(QUEST), choices), "claim");
        ServerboundClaimPacket claimAll = new ServerboundClaimPacket(Optional.empty());
        assertEquals(Map.of(), claimAll.choices(), "Claiming without a quest claims every quest, without choices");
        assertRoundTrip(ServerboundClaimPacket.STREAM_CODEC, claimAll, "claim");
    }

    @Test
    void serverboundConfigureBlockPacket() {
        assertRoundTrip(ServerboundConfigureBlockPacket.STREAM_CODEC,
                new ServerboundConfigureBlockPacket(new BlockPos(5, 70, -9), Map.of("quest", "pack:line/quest", "radius", "4")), "configure_block");
        Map<String, String> tooMany = new HashMap<>();
        for (int i = 0; i < 17; i++) {
            tooMany.put("key" + i, "v");
        }
        assertThrows(EncoderException.class, () -> ServerboundConfigureBlockPacket.STREAM_CODEC.encode(buffer(),
                new ServerboundConfigureBlockPacket(BlockPos.ZERO, tooMany)), "At most 16 settings at once");
    }

    @Test
    void serverboundPackmakerPacket() {
        for (ServerboundPackmakerPacket.PlaytestOp op : ServerboundPackmakerPacket.PlaytestOp.values()) {
            assertRoundTrip(ServerboundPackmakerPacket.STREAM_CODEC,
                    new ServerboundPackmakerPacket(ServerboundPackmakerPacket.PlaytestControl.of(op)), "packmaker_request");
        }
        assertRoundTrip(ServerboundPackmakerPacket.STREAM_CODEC, new ServerboundPackmakerPacket(
                ServerboundPackmakerPacket.PlaytestControl.of(ServerboundPackmakerPacket.PlaytestOp.COMPLETE, QUEST)), "packmaker_request");
        assertRoundTrip(ServerboundPackmakerPacket.STREAM_CODEC, new ServerboundPackmakerPacket(
                ServerboundPackmakerPacket.PlaytestControl.progress(QUEST, "logs", 12)), "packmaker_request");
        assertRoundTrip(ServerboundPackmakerPacket.STREAM_CODEC, new ServerboundPackmakerPacket(new ServerboundPackmakerPacket.FetchStats()),
                "packmaker_request");
        for (ServerboundPackmakerPacket.ItemSource source : ServerboundPackmakerPacket.ItemSource.values()) {
            assertRoundTrip(ServerboundPackmakerPacket.STREAM_CODEC, new ServerboundPackmakerPacket(
                    new ServerboundPackmakerPacket.FetchItems(source, "#minecraft:logs", "")), "packmaker_request");
        }
        assertThrows(EncoderException.class, () -> ServerboundPackmakerPacket.STREAM_CODEC.encode(buffer(), new ServerboundPackmakerPacket(
                new ServerboundPackmakerPacket.FetchItems(ServerboundPackmakerPacket.ItemSource.TAG, "x".repeat(257), ""))),
                "Source values are at most 256 characters");
    }

    @Test
    void serverboundPackmakerPacketRejectsUnknownPlaytestOps() {
        RegistryFriendlyByteBuf buf = buffer();
        buf.writeVarInt(ServerboundPackmakerPacket.Kind.PLAYTEST.ordinal());
        buf.writeVarInt(ServerboundPackmakerPacket.PlaytestOp.values().length);
        assertThrows(DecoderException.class, () -> ServerboundPackmakerPacket.STREAM_CODEC.decode(buf));
    }

    @Test
    void serverboundPartyPacket() {
        for (ServerboundPartyPacket.Action action : ServerboundPartyPacket.Action.values()) {
            assertRoundTrip(ServerboundPartyPacket.STREAM_CODEC, new ServerboundPartyPacket(action, Optional.of(UUID.randomUUID())), "party_action");
        }
        ServerboundPartyPacket refresh = new ServerboundPartyPacket(ServerboundPartyPacket.Action.REFRESH);
        assertEquals(Optional.empty(), refresh.target());
        assertRoundTrip(ServerboundPartyPacket.STREAM_CODEC, refresh, "party_action");
    }

    @Test
    void serverboundPinPacket() {
        assertRoundTrip(ServerboundPinPacket.STREAM_CODEC, new ServerboundPinPacket(QUEST, true), "pin");
        assertRoundTrip(ServerboundPinPacket.STREAM_CODEC, new ServerboundPinPacket(QUEST, false), "pin");
    }

    @Test
    void serverboundSubmitPacket() {
        assertRoundTrip(ServerboundSubmitPacket.STREAM_CODEC, new ServerboundSubmitPacket(QUEST, "iron_ingots"), "submit");
    }
}
