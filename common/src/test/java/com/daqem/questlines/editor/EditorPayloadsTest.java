package com.daqem.questlines.editor;

import com.daqem.questlines.network.ClientboundEditorPacket;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The responses with draft documents. Sending them needs a player and the network, and the open response needs the
 * Arc catalog, which needs the loader platform; both are left to in-game tests.
 */
class EditorPayloadsTest {

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    @Test
    void changesNameWhoChangedWhat() {
        JsonObject files = json("{ \"pack:a\": { \"title\": \"A\" } }");
        ClientboundEditorPacket.Changes changes = EditorPayloads.changes("Alex", files);
        assertEquals("Alex", changes.by());
        assertEquals(files, json(changes.files()));
        assertEquals(changes.files(), changes.json(), "the documents are what the size check measures");
    }

    @Test
    void rejectedListsTheDraftCopiesAndHolders() {
        ClientboundEditorPacket.Rejected rejected = EditorPayloads.rejected(json("{ \"pack:a\": null }"),
                Map.of(Identifier.parse("pack:a"), "Sam"));
        assertEquals(json("{ \"pack:a\": null }"), json(rejected.files()));
        assertEquals(Map.of(Identifier.parse("pack:a"), "Sam"), rejected.holders());
    }
}
