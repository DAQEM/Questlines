package com.daqem.questlines.integration.arc;

import com.daqem.arc.api.action.IActionType;
import com.daqem.arc.api.action.data.IActionDataType;
import com.daqem.arc.api.action.holder.IActionHolderType;
import com.daqem.arc.api.condition.IConditionType;
import com.daqem.arc.api.reward.IRewardType;
import com.daqem.questlines.Questlines;
import net.minecraft.resources.Identifier;

/**
 * Registers Questlines' Arc types: holder, objective progress reward, §9 conditions, action and reward.
 */
public final class QuestlinesArc {

    public static final Identifier HOLDER_ID = Questlines.API.getId("objectives");

    public static final IActionHolderType<ObjectivesHolder> OBJECTIVES_HOLDER =
            IActionHolderType.register(HOLDER_ID, new ObjectivesHolder.Serializer());

    public static final Identifier OBJECTIVE_PROGRESS_ID = Questlines.API.getId("objective_progress");

    public static final IRewardType<ObjectiveProgressReward> OBJECTIVE_PROGRESS =
            IRewardType.register(OBJECTIVE_PROGRESS_ID, new ObjectiveProgressReward.Serializer());

    public static final Identifier FAIL_QUEST_ID = Questlines.API.getId("fail_quest");

    public static final IRewardType<FailQuestReward> FAIL_QUEST =
            IRewardType.register(FAIL_QUEST_ID, new FailQuestReward.Serializer());

    public static final IActionDataType<Identifier> QUEST_ID =
            IActionDataType.register(Questlines.API.getId("quest_id"));

    public static final IActionType<QuestCompleteAction> ON_QUEST_COMPLETE =
            IActionType.register(Questlines.API.getId("on_quest_complete"), new QuestCompleteAction.Serializer());

    public static final IConditionType<QuestCompletedCondition> QUEST_COMPLETED =
            IConditionType.register(Questlines.API.getId("quest_completed"), new QuestCompletedCondition.Serializer());

    public static final IConditionType<QuestActiveCondition> QUEST_ACTIVE =
            IConditionType.register(Questlines.API.getId("quest_active"), new QuestActiveCondition.Serializer());

    public static final IConditionType<QuestlineProgressCondition> QUESTLINE_PROGRESS =
            IConditionType.register(Questlines.API.getId("questline_progress"), new QuestlineProgressCondition.Serializer());

    public static final IRewardType<CompleteObjectiveReward> COMPLETE_OBJECTIVE =
            IRewardType.register(Questlines.API.getId("complete_objective"), new CompleteObjectiveReward.Serializer());

    public static final IConditionType<HasStageCondition> HAS_STAGE =
            IConditionType.register(Questlines.API.getId("has_stage"), new HasStageCondition.Serializer());

    public static final IRewardType<GrantStageReward> GRANT_STAGE =
            IRewardType.register(Questlines.API.getId("grant_stage"), new GrantStageReward.Serializer());

    public static final IRewardType<UnlockQuestReward> UNLOCK_QUEST =
            IRewardType.register(Questlines.API.getId("unlock_quest"), new UnlockQuestReward.Serializer());

    public static final Identifier ITEM_COMPONENTS_ID = Questlines.API.getId("item_components");

    public static final IConditionType<ItemComponentsCondition> ITEM_COMPONENTS =
            IConditionType.register(ITEM_COMPONENTS_ID, new ItemComponentsCondition.Serializer());

    private QuestlinesArc() {
    }

    /**
     * Empty on purpose: the first call runs this class's static initializer, whose field initializers register every
     * type with Arc. Called during mod initialization, while Arc's registries are still open.
     */
    public static void ensureRegistered() {
    }
}
