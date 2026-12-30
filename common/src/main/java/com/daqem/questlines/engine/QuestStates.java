package com.daqem.questlines.engine;

import com.daqem.questlines.book.AcceptMode;
import com.daqem.questlines.book.ObjectiveOrder;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.Requirement;
import com.daqem.questlines.book.Visibility;
import com.daqem.questlines.book.objective.Objective;
import com.daqem.questlines.progress.PlayerQuestData;
import com.daqem.questlines.progress.QuestProgress;
import com.daqem.questlines.progress.QuestState;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure state calculations: unlocks, quest state, objective order and visibility. No side effects, so it is easy to test.
 */
public final class QuestStates {

    private QuestStates() {
    }

    /** Completed at least once. A repeating quest that started over still counts for requirements. */
    public static boolean isCompleted(PlayerQuestData data, Identifier quest) {
        QuestProgress progress = data.get(quest);
        return progress.isCompleted() || progress.completions() > 0;
    }

    public static boolean isStarted(PlayerQuestData data, Identifier quest) {
        return data.get(quest).isStarted();
    }

    /**
     * True when another quest in the same exclusive group is already completed, or (for {@link AcceptMode#MANUAL}
     * quests) already accepted.
     */
    public static boolean isExcluded(QuestBook book, PlayerQuestData data, Quest quest) {
        String group = quest.exclusiveGroup();
        if (group == null) {
            return false;
        }
        QuestProgress own = data.get(quest.id());
        if (own.isCompleted() || (quest.accept() == AcceptMode.MANUAL && own.isAccepted())) {
            return false;
        }
        for (Quest sibling : book.questsInExclusiveGroup(group)) {
            if (sibling.id().equals(quest.id())) {
                continue;
            }
            QuestProgress siblingProgress = data.get(sibling.id());
            if (siblingProgress.isCompleted() || (sibling.accept() == AcceptMode.MANUAL && siblingProgress.isAccepted())) {
                return true;
            }
        }
        return false;
    }

    /**
     * True when the quest's objectives may currently collect progress (either active, or {@code progress_before_unlock})
     * and no admin locked the quest for the player.
     */
    public static boolean canProgress(QuestBook book, PlayerQuestData data, Quest quest) {
        if (data.isLocked(quest.id())) {
            return false;
        }
        return canProgress(quest, state(book, data, quest));
    }

    /** {@link #canProgress(QuestBook, PlayerQuestData, Quest)} for a quest whose state is already known. */
    public static boolean canProgress(Quest quest, QuestState s) {
        return s == QuestState.ACTIVE || (quest.progressBeforeUnlock() && (s == QuestState.LOCKED || s == QuestState.AVAILABLE));
    }

    public static boolean isObjectiveCompleted(QuestBook book, PlayerQuestData data, Identifier questId, String objectiveId) {
        QuestProgress progress = data.get(questId);
        Quest quest = book.quest(questId);
        if (quest == null) {
            return false;
        }
        Objective objective = quest.objective(objectiveId);
        if (objective == null) {
            return false;
        }
        if (progress.count(objectiveId) >= objective.count()) {
            return true;
        }
        return progress.isCompleted() && !objective.optional();
    }

    public static boolean isObjectiveStarted(QuestBook book, PlayerQuestData data, Identifier questId, String objectiveId) {
        QuestProgress progress = data.get(questId);
        if (progress.count(objectiveId) > 0) {
            return true;
        }
        Quest quest = book.quest(questId);
        if (quest == null) {
            return false;
        }
        Objective objective = quest.objective(objectiveId);
        return objective != null && progress.isCompleted() && !objective.optional();
    }

    /**
     * True when the objective at {@code index} can currently receive progress. In {@link ObjectiveOrder#SEQUENTIAL}
     * quests, every earlier required objective must be complete first.
     */
    public static boolean isObjectiveUnlocked(Quest quest, QuestProgress progress, int index) {
        if (index < 0 || index >= quest.objectives().size()) {
            return false;
        }
        if (progress.isCompleted() || quest.objectivesOrder() == ObjectiveOrder.ANY) {
            return true;
        }
        for (int i = 0; i < index; i++) {
            Objective earlier = quest.objectives().get(i);
            if (!earlier.optional() && progress.count(earlier.id()) < earlier.count()) {
                return false;
            }
        }
        return true;
    }

    /**
     * True once a quest with {@code reveal_after_objectives: N} has N objectives done (or is completed), or when the
     * quest reveals everything from the start.
     */
    public static boolean isRevealed(Quest quest, QuestProgress progress) {
        int needed = quest.revealAfterObjectives();
        if (needed <= 0 || needed >= quest.objectives().size() || progress.isCompleted()) {
            return true;
        }
        int done = 0;
        for (Objective objective : quest.objectives()) {
            if (progress.count(objective.id()) >= objective.count() && ++done >= needed) {
                return true;
            }
        }
        return false;
    }

    /**
     * True when the objective at {@code index} is still hidden behind {@code reveal_after_objectives} and is shown
     * as a "???" placeholder: everything after the first N objectives until N objectives are done.
     */
    public static boolean isObjectivePlaceholder(Quest quest, QuestProgress progress, int index) {
        return index >= quest.revealAfterObjectives() && quest.revealAfterObjectives() > 0 && !isRevealed(quest, progress);
    }

    /**
     * True when the objective at {@code index} should be shown to the player (handling {@code hidden_until_previous}).
     */
    public static boolean isObjectiveVisible(Quest quest, QuestProgress progress, int index) {
        if (index < 0 || index >= quest.objectives().size()) {
            return false;
        }
        if (progress.isCompleted() || index == 0) {
            return true;
        }
        Objective objective = quest.objectives().get(index);
        if (!objective.hiddenUntilPrevious()) {
            return true;
        }
        if (quest.objectivesOrder() == ObjectiveOrder.SEQUENTIAL) {
            return isObjectiveUnlocked(quest, progress, index);
        }
        Objective previous = quest.objectives().get(index - 1);
        return progress.count(previous.id()) >= previous.count();
    }

    /**
     * True when every non-optional, non-excluded quest in the questline is completed. If every eligible quest in the
     * questline is optional, true when at least one of them is completed. An empty questline is never completed.
     */
    public static boolean isQuestlineCompleted(QuestBook book, PlayerQuestData data, Identifier questlineId) {
        List<Quest> quests = book.questsIn(questlineId);
        if (quests.isEmpty()) {
            return false;
        }
        boolean anyRequired = false;
        boolean anyOptionalDone = false;
        for (Quest quest : quests) {
            if (isExcluded(book, data, quest)) {
                continue;
            }
            boolean done = isCompleted(data, quest.id());
            if (quest.optional()) {
                anyOptionalDone |= done;
            } else {
                anyRequired = true;
                if (!done) {
                    return false;
                }
            }
        }
        return anyRequired || anyOptionalDone;
    }

    /** True when any quest in the questline has started. */
    public static boolean isQuestlineStarted(QuestBook book, PlayerQuestData data, Identifier questlineId) {
        for (Quest quest : book.questsIn(questlineId)) {
            if (isStarted(data, quest.id())) {
                return true;
            }
        }
        return false;
    }

    public static boolean isRequirementMet(QuestBook book, PlayerQuestData data, Requirement requirement) {
        return switch (requirement.kind()) {
            case QUEST -> requirement.state() == Requirement.State.STARTED
                    ? isStarted(data, requirement.target())
                    : isCompleted(data, requirement.target());
            case QUESTLINE -> requirement.state() == Requirement.State.STARTED
                    ? isQuestlineStarted(book, data, requirement.target())
                    : isQuestlineCompleted(book, data, requirement.target());
            case OBJECTIVE -> requirement.state() == Requirement.State.STARTED
                    ? isObjectiveStarted(book, data, requirement.target(), requirement.objective())
                    : isObjectiveCompleted(book, data, requirement.target(), requirement.objective());
        };
    }

    /** True when the graph {@code requires} list is satisfied (ignoring Arc condition requirements). */
    public static boolean areGraphRequirementsMet(QuestBook book, PlayerQuestData data, Quest quest) {
        List<Requirement> requirements = quest.requires();
        if (requirements.isEmpty()) {
            return true;
        }
        int met = 0;
        for (Requirement requirement : requirements) {
            if (isRequirementMet(book, data, requirement)) {
                met++;
            }
        }
        return quest.requirementMode().isSatisfied(met, requirements.size());
    }

    public static boolean isUnlocked(QuestBook book, PlayerQuestData data, Quest quest) {
        if (data.isForceUnlocked(quest.id())) {
            return true;
        }
        if (quest.timing().windowed() && !quest.timing().isOpen(System.currentTimeMillis())) {
            return false;
        }
        if (!areGraphRequirementsMet(book, data, quest)) {
            return false;
        }
        return quest.conditions().isEmpty() || data.isConditionsMet(quest.id());
    }

    public static QuestState state(QuestBook book, PlayerQuestData data, Quest quest) {
        QuestProgress progress = data.get(quest.id());
        if (progress.isCompleted()) {
            return progress.isClaimed() || quest.rewards().isEmpty() ? QuestState.CLAIMED : QuestState.COMPLETED;
        }
        if (progress.isFailed()) {
            return QuestState.FAILED;
        }
        if (isExcluded(book, data, quest)) {
            return QuestState.EXCLUDED;
        }
        if (!isUnlocked(book, data, quest)) {
            return QuestState.LOCKED;
        }
        if (quest.accept() == AcceptMode.MANUAL && !progress.isAccepted()) {
            return QuestState.AVAILABLE;
        }
        return QuestState.ACTIVE;
    }

    /** True when every non-optional objective has reached its target (and at least one objective exists or all are optional). */
    public static boolean objectivesDone(Quest quest, QuestProgress progress) {
        boolean anyRequired = false;
        boolean anyOptionalDone = false;
        for (Objective objective : quest.objectives()) {
            boolean done = progress.count(objective.id()) >= objective.count();
            if (objective.optional()) {
                anyOptionalDone |= done;
            } else {
                anyRequired = true;
                if (!done) {
                    return false;
                }
            }
        }
        // A quest with only optional objectives needs at least one of them.
        return anyRequired || anyOptionalDone || quest.objectives().isEmpty();
    }

    /**
     * Visibility of every quest for a player, resolving {@link Visibility#REQUIREMENTS_VISIBLE} recursively.
     */
    public static Map<Identifier, Boolean> visibility(QuestBook book, PlayerQuestData data) {
        Map<Identifier, Boolean> result = HashMap.newHashMap(book.quests().size());
        for (Quest quest : book.quests()) {
            isVisible(book, data, quest, result, 0);
        }
        return result;
    }

    /** Visibility of a single quest for a player, resolving {@link Visibility#REQUIREMENTS_VISIBLE} recursively. */
    public static boolean isVisible(QuestBook book, PlayerQuestData data, Quest quest) {
        return isVisible(book, data, quest, new HashMap<>(), 0);
    }

    private static boolean isVisible(QuestBook book, PlayerQuestData data, Quest quest, Map<Identifier, Boolean> cache, int depth) {
        Boolean cached = cache.get(quest.id());
        if (cached != null) {
            return cached;
        }
        QuestState state = state(book, data, quest);
        boolean visible = switch (quest.visibility()) {
            case ALWAYS -> true;
            case NEVER -> false;
            case UNLOCKED -> state != QuestState.LOCKED;
            case COMPLETED -> state.isDone();
            case REQUIREMENTS_VISIBLE -> {
                if (state != QuestState.LOCKED || quest.requires().isEmpty()) {
                    yield true;
                }
                if (depth > 64) {
                    yield false;
                }
                boolean any = false;
                for (Requirement requirement : quest.requires()) {
                    if (requirement.kind() == Requirement.Kind.QUESTLINE) {
                        for (Quest member : book.questsIn(requirement.target())) {
                            if (isVisible(book, data, member, cache, depth + 1)) {
                                any = true;
                                break;
                            }
                        }
                        if (any) {
                            break;
                        }
                    } else {
                        Quest requiredQuest = book.quest(requirement.target());
                        if (requiredQuest != null && isVisible(book, data, requiredQuest, cache, depth + 1)) {
                            any = true;
                            break;
                        }
                    }
                }
                yield any;
            }
        };
        cache.put(quest.id(), visible);
        return visible;
    }
}
