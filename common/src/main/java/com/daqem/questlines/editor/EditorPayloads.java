package com.daqem.questlines.editor;

import com.daqem.knot.Knot;
import com.daqem.questlines.Questlines;
import com.daqem.questlines.book.files.BookFiles;
import com.daqem.questlines.book.parse.Definitions;
import com.daqem.questlines.network.ClientboundEditorPacket;
import com.google.gson.JsonObject;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

/**
 * The editor server's responses that carry draft documents, and the sending itself, which turns a response too large
 * for one packet into an error.
 */
final class EditorPayloads {

    private EditorPayloads() {
    }

    static void send(ServerPlayer player, String token, ClientboundEditorPacket.Response response) {
        if (response.json().getBytes(StandardCharsets.UTF_8).length > ClientboundEditorPacket.MAX_PAYLOAD) {
            Questlines.API.LOGGER.warn("Editor response {} for {} is too large to send", response.kind(), player.getScoreboardName());
            response = ClientboundEditorPacket.Failed.of("questlines.editor.error.too_large");
        }
        Knot.NETWORKING.sendToPlayer(player, new ClientboundEditorPacket(token, response));
    }

    /** {@link ClientboundEditorPacket.Opened}: the catalog, the draft, file origins and conflicts. */
    static ClientboundEditorPacket.Opened open(SharedDraft draft, BookFiles live, UUID player, int session) {
        JsonObject data = new JsonObject();
        data.add("catalog", ArcCatalog.addTo(Definitions.catalog()));
        JsonObject files = new JsonObject();
        draft.documents.forEach((id, doc) -> files.add(id.toString(), doc));
        data.add("files", files);
        JsonObject origins = new JsonObject();
        live.origins.forEach((id, origin) -> origins.addProperty(id.toString(), origin));
        data.add("origins", origins);
        data.add("conflicts", draft.conflictsJson());
        return new ClientboundEditorPacket.Opened(player, session, data.toString());
    }

    /** {@link ClientboundEditorPacket.Changes}: changed documents and who changed them; an empty name means the files. */
    static ClientboundEditorPacket.Changes changes(String by, JsonObject files) {
        return new ClientboundEditorPacket.Changes(by, files.toString());
    }

    /** {@link ClientboundEditorPacket.Rejected}: the draft's copy of each refused document and who holds it. */
    static ClientboundEditorPacket.Rejected rejected(JsonObject refused, Map<Identifier, String> holders) {
        return new ClientboundEditorPacket.Rejected(refused.toString(), Map.copyOf(holders));
    }
}
