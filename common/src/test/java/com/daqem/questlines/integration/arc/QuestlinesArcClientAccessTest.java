package com.daqem.questlines.integration.arc;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuestlinesArcClientAccessTest {

    @AfterEach
    void resetClientAccess() {
        QuestlinesArcClientAccess.set(null);
    }

    @Test
    void defaultsToNoopClientAccess() {
        Identifier id = Identifier.parse("test:intro/welcome");
        assertFalse(QuestlinesArcClientAccess.get().isQuestCompleted(id));
        assertFalse(QuestlinesArcClientAccess.get().isQuestActive(id));
        assertFalse(QuestlinesArcClientAccess.get().isQuestlineProgressMet(id, 1, 0.0));
        assertNull(QuestlinesArcClientAccess.get().questTitle(id));
        assertNull(QuestlinesArcClientAccess.get().questlineTitle(id));
    }

    @Test
    void installedClientAccessProvidesTitlesAndState() {
        Identifier questId = Identifier.parse("test:intro/welcome");
        Identifier lineId = Identifier.parse("test:intro");
        QuestlinesArcClientAccess.set(new QuestlinesArcClientAccess.Access() {
            @Override
            public boolean isQuestCompleted(Identifier id) {
                return id.equals(questId);
            }

            @Override
            public boolean isQuestActive(Identifier id) {
                return false;
            }

            @Override
            public boolean isQuestlineProgressMet(Identifier id, int minCount, double minPercent) {
                return id.equals(lineId) && minCount <= 2;
            }

            @Override
            public @Nullable Component questTitle(Identifier id) {
                return id.equals(questId) ? Component.literal("Welcome!") : null;
            }

            @Override
            public @Nullable Component questlineTitle(Identifier id) {
                return id.equals(lineId) ? Component.literal("Intro Line") : null;
            }
        });

        assertTrue(QuestlinesArcClientAccess.get().isQuestCompleted(questId));
        assertFalse(QuestlinesArcClientAccess.get().isQuestActive(questId));
        assertTrue(QuestlinesArcClientAccess.get().isQuestlineProgressMet(lineId, 2, 0.0));
        assertEquals("Welcome!", QuestlinesArcClientAccess.get().questTitle(questId).getString());
        assertEquals("Intro Line", QuestlinesArcClientAccess.get().questlineTitle(lineId).getString());

        QuestlineProgressCondition condition = new QuestlineProgressCondition(false, lineId, 2, 0.0);
        assertEquals(lineId, condition.questlineId());
    }

    @Test
    void questlineProgressRuleIsSharedByServerAndClient() {
        // Without min or min_percent the questline itself must be completed.
        assertTrue(QuestlineProgressCondition.isMet(1, 3, true, 0, 0.0));
        assertFalse(QuestlineProgressCondition.isMet(3, 3, false, 0, 0.0));
        // min counts completed quests, min_percent the share of all quests.
        assertTrue(QuestlineProgressCondition.isMet(2, 5, false, 2, 0.0));
        assertFalse(QuestlineProgressCondition.isMet(1, 5, true, 2, 0.0));
        assertTrue(QuestlineProgressCondition.isMet(2, 4, false, 0, 50.0));
        assertFalse(QuestlineProgressCondition.isMet(1, 4, true, 0, 50.0));
        assertFalse(QuestlineProgressCondition.isMet(3, 4, false, 4, 50.0));
        // An empty questline never meets it.
        assertFalse(QuestlineProgressCondition.isMet(0, 0, true, 0, 0.0));
    }
}
