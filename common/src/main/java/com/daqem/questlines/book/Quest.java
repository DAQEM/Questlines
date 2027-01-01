package com.daqem.questlines.book;

import com.daqem.arc.api.condition.ICondition;
import com.daqem.questlines.book.objective.Objective;
import com.daqem.questlines.book.reward.ChoiceReward;
import com.daqem.questlines.book.reward.Reward;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStackTemplate;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * A quest definition. Immutable once loaded.
 *
 * @param revealAfterObjectives {@code reveal_after_objectives}: while fewer objectives are done, only the first this
 *                              many objectives are shown and the rest, and the rewards, are sent as "???"; 0 shows all
 * @param placeholder           {@code placeholder}: while the quest is not visible, a "???" node is sent in its place
 */
public record Quest(
        Identifier id,
        Identifier questline,
        Component title,
        Component subtitle,
        List<Component> description,
        List<Component> completionText,
        @Nullable ItemStackTemplate icon,
        float x,
        float y,
        float size,
        QuestShape shape,
        List<Requirement> requires,
        RequirementMode requirementMode,
        List<ICondition> conditions,
        @Nullable String exclusiveGroup,
        AcceptMode accept,
        boolean progressBeforeUnlock,
        ObjectiveOrder objectivesOrder,
        Visibility visibility,
        boolean hideDetailsUntilUnlocked,
        boolean optional,
        ClaimMode claim,
        List<Identifier> aliases,
        List<String> tags,
        List<Objective> objectives,
        List<Reward> rewards,
        List<Reward> onComplete,
        QuestTiming timing,
        ProgressScope scope,
        int revealAfterObjectives,
        boolean placeholder,
        @Nullable Waypoint waypoint
) {

    /** A quest without {@code reveal_after_objectives}, a hidden placeholder or a waypoint. */
    public Quest(Identifier id, Identifier questline, Component title, Component subtitle, List<Component> description,
                 List<Component> completionText, @Nullable ItemStackTemplate icon, float x, float y, float size,
                 QuestShape shape, List<Requirement> requires, RequirementMode requirementMode, List<ICondition> conditions,
                 @Nullable String exclusiveGroup, AcceptMode accept, boolean progressBeforeUnlock,
                 ObjectiveOrder objectivesOrder, Visibility visibility, boolean hideDetailsUntilUnlocked, boolean optional,
                 ClaimMode claim, List<Identifier> aliases, List<String> tags, List<Objective> objectives,
                 List<Reward> rewards, List<Reward> onComplete, QuestTiming timing, ProgressScope scope) {
        this(id, questline, title, subtitle, description, completionText, icon, x, y, size, shape, requires,
                requirementMode, conditions, exclusiveGroup, accept, progressBeforeUnlock, objectivesOrder, visibility,
                hideDetailsUntilUnlocked, optional, claim, aliases, tags, objectives, rewards, onComplete, timing, scope,
                0, false, null);
    }

    /**
     * Places shown in the quest book: the quest's own {@code waypoint} first, then any location objectives
     * ({@code in_area}) point to.
     */
    public List<Waypoint> waypoints() {
        List<Waypoint> result = new ArrayList<>();
        if (waypoint != null) {
            result.add(waypoint);
        }
        for (Objective objective : objectives) {
            Waypoint objectiveWaypoint = objective.waypoint();
            if (objectiveWaypoint != null && !result.contains(objectiveWaypoint)) {
                result.add(objectiveWaypoint);
            }
        }
        return result;
    }

    public @Nullable Objective objective(String objectiveId) {
        for (Objective objective : objectives) {
            if (objective.id().equals(objectiveId)) {
                return objective;
            }
        }
        return null;
    }

    public int indexOfObjective(String objectiveId) {
        for (int i = 0; i < objectives.size(); i++) {
            if (objectives.get(i).id().equals(objectiveId)) {
                return i;
            }
        }
        return -1;
    }

    public boolean hasChoiceReward() {
        for (Reward reward : rewards) {
            if (reward instanceof ChoiceReward) {
                return true;
            }
        }
        return false;
    }

    /**
     * The icon to draw on the canvas: the explicit icon, else the first objective icon, else null.
     */
    public @Nullable ItemStackTemplate displayIcon() {
        if (icon != null) {
            return icon;
        }
        for (Objective objective : objectives) {
            ItemStackTemplate objectiveIcon = objective.displayIcon();
            if (objectiveIcon != null) {
                return objectiveIcon;
            }
        }
        return null;
    }
}
