package com.daqem.questlines.client.data;

import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.progress.QuestState;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class QuestlineCompletionTest {

    private static final Identifier LINE_A = Identifier.fromNamespaceAndPath("test", "a");
    private static final Identifier LINE_B = Identifier.fromNamespaceAndPath("test", "b");

    @Test
    void onlyTransitionsWhileOnlineTrigger() {
        QuestlineCompletion completion = new QuestlineCompletion();
        // First sync after joining: line B is already done, nothing fires.
        assertEquals(List.of(), completion.update(Map.of(LINE_A, false, LINE_B, true)));
        assertEquals(List.of(), completion.update(Map.of(LINE_A, false, LINE_B, true)));
        assertEquals(List.of(LINE_A), completion.update(Map.of(LINE_A, true, LINE_B, true)));
        // Stays complete: no repeat.
        assertEquals(List.of(), completion.update(Map.of(LINE_A, true, LINE_B, true)));
        // Reset by an admin, then completed again: fires again.
        assertEquals(List.of(), completion.update(Map.of(LINE_A, false, LINE_B, true)));
        assertEquals(List.of(LINE_A), completion.update(Map.of(LINE_A, true, LINE_B, true)));
    }

    @Test
    void emptyBookForgetsTheBaseline() {
        QuestlineCompletion completion = new QuestlineCompletion();
        completion.update(Map.of(LINE_A, false));
        completion.update(Map.of());
        // After leaving and joining another world the first sync is a baseline again.
        assertEquals(List.of(), completion.update(Map.of(LINE_A, true)));
    }

    private static QuestView quest(String path, boolean optional) {
        return QuestView.builder(Identifier.fromNamespaceAndPath("test", path), LINE_A, Component.literal(path))
                .optional(optional).build();
    }

    @Test
    void requiredQuestsLeaveOutOptionalAndExcludedQuests() {
        List<QuestView> quests = List.of(quest("a", false), quest("b", false), quest("c", true), quest("d", false));
        Identifier excluded = Identifier.fromNamespaceAndPath("test", "d");
        assertEquals(2, QuestlineCompletion.requiredQuests(quests,
                id -> id.equals(excluded) ? QuestState.EXCLUDED : QuestState.CLAIMED));
    }

    @Test
    void onlyOptionalQuestsNeedNone() {
        // Complete after any one of them, so the card shows no "All N quests done".
        List<QuestView> quests = List.of(quest("a", true), quest("b", true), quest("c", true));
        assertEquals(0, QuestlineCompletion.requiredQuests(quests, id -> QuestState.CLAIMED));
    }
}
