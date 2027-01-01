package com.daqem.questlines.client.data;

import com.daqem.questlines.book.QuestShape;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.progress.QuestState;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SeenQuestsTest {

    private static QuestView quest(String path, boolean autoClaim) {
        return QuestView.builder(Identifier.fromNamespaceAndPath("test", path), Identifier.fromNamespaceAndPath("test", "line"),
                Component.literal(path)).shape(QuestShape.SQUARE).autoClaim(autoClaim).build();
    }

    @Test
    void onlyUnlockedAndClaimableQuestsAreNew() {
        SeenQuests seen = new SeenQuests();
        QuestView manual = quest("manual", false);
        QuestView auto = quest("auto", true);
        assertFalse(seen.isNew(manual, QuestState.LOCKED));
        assertTrue(seen.isNew(manual, QuestState.AVAILABLE));
        assertTrue(seen.isNew(manual, QuestState.ACTIVE));
        assertTrue(seen.isNew(manual, QuestState.COMPLETED));
        assertFalse(seen.isNew(auto, QuestState.COMPLETED));
        assertFalse(seen.isNew(manual, QuestState.CLAIMED));
        assertFalse(seen.isNew(manual, QuestState.FAILED));
    }

    @Test
    void seenQuestBecomesNewAgainWhenItTurnsClaimable() {
        SeenQuests seen = new SeenQuests();
        QuestView quest = quest("a", false);
        seen.markSeen(quest, QuestState.AVAILABLE);
        assertFalse(seen.isNew(quest, QuestState.AVAILABLE));
        // Starting it is the same stage.
        assertFalse(seen.isNew(quest, QuestState.ACTIVE));
        assertTrue(seen.isNew(quest, QuestState.COMPLETED));
        seen.markSeen(quest, QuestState.COMPLETED);
        assertFalse(seen.isNew(quest, QuestState.COMPLETED));
    }

    @Test
    void viewsCountForTheSidebarAtOnceButForNodesOnlyAfterCommit() {
        SeenQuests seen = new SeenQuests();
        QuestView quest = quest("a", false);
        seen.viewed(quest, QuestState.AVAILABLE);
        assertTrue(seen.isNew(quest, QuestState.AVAILABLE));
        assertFalse(seen.isUnviewed(quest, QuestState.AVAILABLE));
        seen.commit();
        assertFalse(seen.isNew(quest, QuestState.AVAILABLE));
        // A view in an older stage does not hide a newer one.
        seen.viewed(quest, QuestState.ACTIVE);
        assertTrue(seen.isUnviewed(quest, QuestState.COMPLETED));
    }

    @Test
    void pruneForgetsQuestsThatLeftTheirStage() {
        SeenQuests seen = new SeenQuests();
        QuestView repeatable = quest("repeatable", false);
        seen.markSeen(repeatable, QuestState.AVAILABLE);
        Map<Identifier, QuestState> states = new HashMap<>(Map.of(repeatable.id(), QuestState.CLAIMED));
        seen.prune(id -> id.equals(repeatable.id()) ? repeatable : null, states::get);
        // Reset to available later: new again.
        assertTrue(seen.isNew(repeatable, QuestState.AVAILABLE));
    }

    @Test
    void savesAndLoadsPerFile(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("server").resolve("player.json");
        SeenQuests seen = new SeenQuests();
        seen.load(file);
        QuestView a = quest("a", false);
        QuestView b = quest("b", false);
        seen.markSeen(a, QuestState.AVAILABLE);
        seen.markSeen(b, QuestState.COMPLETED);
        seen.save();
        assertTrue(Files.readString(file).contains("\"test:b\": \"claimable\""));

        SeenQuests other = new SeenQuests();
        other.load(file);
        assertFalse(other.isNew(a, QuestState.AVAILABLE));
        assertFalse(other.isNew(b, QuestState.COMPLETED));
        assertTrue(other.isNew(a, QuestState.COMPLETED));

        other.load(dir.resolve("other.json"));
        assertTrue(other.isNew(a, QuestState.AVAILABLE));
    }

    @Test
    void brokenFileIsIgnored(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("seen.json");
        Files.writeString(file, "{not json");
        SeenQuests seen = new SeenQuests();
        seen.load(file);
        assertTrue(seen.isNew(quest("a", false), QuestState.AVAILABLE));
    }

    @Test
    void sanitizesServerKeys() {
        assertEquals("play.example.org_25565", SeenQuests.sanitize("Play.Example.org:25565"));
        assertEquals("local_new_world", SeenQuests.sanitize("local_New World"));
        assertEquals("unknown", SeenQuests.sanitize(".."));
        assertEquals("unknown", SeenQuests.sanitize(""));
    }
}
