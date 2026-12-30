package com.daqem.questlines.integration.arc;

import com.daqem.arc.registry.ArcRegistry;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

/** {@link QuestlinesArc} registers each Questlines Arc type in Arc's registries under its {@code questlines:} id. */
class QuestlinesArcTest {

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("questlines", path);
    }

    @Test
    void registersTheRewards() {
        QuestlinesArc.ensureRegistered();
        assertEquals(id("objective_progress"), ArcRegistry.REWARD.getKey(QuestlinesArc.OBJECTIVE_PROGRESS));
        assertEquals(id("fail_quest"), ArcRegistry.REWARD.getKey(QuestlinesArc.FAIL_QUEST));
        assertEquals(id("complete_objective"), ArcRegistry.REWARD.getKey(QuestlinesArc.COMPLETE_OBJECTIVE));
        assertEquals(id("grant_stage"), ArcRegistry.REWARD.getKey(QuestlinesArc.GRANT_STAGE));
        assertEquals(id("unlock_quest"), ArcRegistry.REWARD.getKey(QuestlinesArc.UNLOCK_QUEST));
        assertEquals(QuestlinesArc.OBJECTIVE_PROGRESS_ID, QuestlinesArc.OBJECTIVE_PROGRESS.getIdentifier());
        assertEquals(QuestlinesArc.FAIL_QUEST_ID, QuestlinesArc.FAIL_QUEST.getIdentifier());
        assertInstanceOf(GrantStageReward.Serializer.class, QuestlinesArc.GRANT_STAGE.getSerializer());
    }

    @Test
    void registersTheConditions() {
        assertEquals(id("quest_completed"), ArcRegistry.CONDITION.getKey(QuestlinesArc.QUEST_COMPLETED));
        assertEquals(id("quest_active"), ArcRegistry.CONDITION.getKey(QuestlinesArc.QUEST_ACTIVE));
        assertEquals(id("questline_progress"), ArcRegistry.CONDITION.getKey(QuestlinesArc.QUESTLINE_PROGRESS));
        assertEquals(id("has_stage"), ArcRegistry.CONDITION.getKey(QuestlinesArc.HAS_STAGE));
        assertEquals(QuestlinesArc.ITEM_COMPONENTS_ID, ArcRegistry.CONDITION.getKey(QuestlinesArc.ITEM_COMPONENTS));
        assertEquals(id("item_components"), QuestlinesArc.ITEM_COMPONENTS_ID);
    }

    @Test
    void registersTheActionHolderActionAndDataType() {
        assertEquals(id("objectives"), ArcRegistry.ACTION_HOLDER.getKey(QuestlinesArc.OBJECTIVES_HOLDER));
        assertEquals(id("on_quest_complete"), ArcRegistry.ACTION.getKey(QuestlinesArc.ON_QUEST_COMPLETE));
        assertInstanceOf(QuestCompleteAction.Serializer.class, QuestlinesArc.ON_QUEST_COMPLETE.getSerializer());
        assertEquals(id("quest_id"), QuestlinesArc.QUEST_ID.getIdentifier());
    }
}
