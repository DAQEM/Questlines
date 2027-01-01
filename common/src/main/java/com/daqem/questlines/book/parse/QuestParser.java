package com.daqem.questlines.book.parse;

import com.daqem.arc.api.condition.ICondition;
import com.daqem.questlines.book.AcceptMode;
import com.daqem.questlines.book.BookProblem;
import com.daqem.questlines.book.ClaimMode;
import com.daqem.questlines.book.ObjectiveOrder;
import com.daqem.questlines.book.ProgressScope;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestDefaults;
import com.daqem.questlines.book.QuestShape;
import com.daqem.questlines.book.QuestTiming;
import com.daqem.questlines.book.Questline;
import com.daqem.questlines.book.Requirement;
import com.daqem.questlines.book.RequirementMode;
import com.daqem.questlines.book.Visibility;
import com.daqem.questlines.book.Waypoint;
import com.daqem.questlines.book.objective.Objective;
import com.daqem.questlines.book.reward.ChoiceReward;
import com.daqem.questlines.book.reward.Reward;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.GsonHelper;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Reads one quest file. Quest settings the file leaves out come from its questline's defaults. Settings that parse
 * but have no effect are reported as warnings.
 */
final class QuestParser {

    private final List<BookProblem> problems;

    QuestParser(List<BookProblem> problems) {
        this.problems = problems;
    }

    /** {@code context} names the quest and holds the book's reward tables. */
    Quest parse(ParseContext context, Questline questline, JsonObject source) {
        Identifier id = context.quest();
        JsonObject json = Definitions.check(context, Definitions.Kind.QUEST, "quest", source);
        QuestDefaults defaults = questline.defaults();

        Component title = parseTitle(context, json);
        Component subtitle = context.translatableText(json, "subtitle", ParseContext.langKey("quest", id, "subtitle"));
        float[] position = json.has("position")
                ? FieldException.at("position", () -> parsePosition(json.get("position")))
                : new float[]{0, 0};
        List<Requirement> requires = parseRequires(id, json);
        RequirementMode requirementMode = json.has("requirement_mode")
                ? FieldException.at("requirement_mode", () -> RequirementMode.parse(json.get("requirement_mode"), json))
                : RequirementMode.ALL;
        List<ICondition> conditions = parseConditions(id, json);
        List<Identifier> aliases = parseAliases(id, json);
        Set<String> tags = parseTags(json);
        List<Objective> objectives = parseObjectives(context, json);
        if (objectives.isEmpty()) {
            problems.add(new BookProblem(id, false, "Quest has no objectives and completes as soon as it unlocks", "objectives"));
        }
        List<Reward> rewards = parseRewards(context, json);
        List<Reward> onComplete = parseOnComplete(context, json);
        String exclusiveGroup = parseExclusiveGroup(json);
        AcceptMode accept = json.has("accept")
                ? FieldException.at("accept", () -> AcceptMode.parse(GsonHelper.getAsString(json, "accept")))
                : defaults.accept();
        boolean progressBeforeUnlock = GsonHelper.getAsBoolean(json, "progress_before_unlock", defaults.progressBeforeUnlock());
        ObjectiveOrder objectivesOrder = json.has("objectives_order")
                ? FieldException.at("objectives_order", () -> ObjectiveOrder.parse(GsonHelper.getAsString(json, "objectives_order")))
                : defaults.objectivesOrder();
        ClaimMode claim = json.has("claim")
                ? FieldException.at("claim", () -> ClaimMode.parse(GsonHelper.getAsString(json, "claim")))
                : defaults.claim();
        int revealAfterObjectives = parseRevealAfterObjectives(json);
        Quest quest = new Quest(
                id,
                questline.id(),
                title,
                subtitle == null ? Component.empty() : subtitle,
                context.translatableLines(json, "description", ParseContext.langKey("quest", id, "description")),
                context.translatableLines(json, "completion_text", ParseContext.langKey("quest", id, "completion_text")),
                context.optionalIcon(json, "icon"),
                position[0],
                position[1],
                FieldException.at("size", () -> GsonHelper.getAsFloat(json, "size", defaults.size())),
                json.has("shape") ? FieldException.at("shape", () -> QuestShape.parse(GsonHelper.getAsString(json, "shape"))) : defaults.shape(),
                List.copyOf(requires),
                requirementMode,
                List.copyOf(conditions),
                exclusiveGroup,
                accept,
                progressBeforeUnlock,
                objectivesOrder,
                json.has("visibility")
                        ? FieldException.at("visibility", () -> Visibility.parse(GsonHelper.getAsString(json, "visibility")))
                        : defaults.visibility(),
                GsonHelper.getAsBoolean(json, "hide_details_until_unlocked", defaults.hideDetailsUntilUnlocked()),
                GsonHelper.getAsBoolean(json, "optional", false),
                claim,
                List.copyOf(aliases),
                List.copyOf(tags),
                List.copyOf(objectives),
                List.copyOf(rewards),
                List.copyOf(onComplete),
                QuestTiming.parse(json, id),
                json.has("scope") ? FieldException.at("scope", () -> ProgressScope.parse(GsonHelper.getAsString(json, "scope"))) : defaults.scope(),
                revealAfterObjectives,
                GsonHelper.getAsBoolean(json, "placeholder", false),
                json.has("waypoint") ? FieldException.at("waypoint", () -> Waypoint.parse(context, json.get("waypoint"))) : null);
        warnAboutIneffectiveSettings(quest, objectives.size());
        return quest;
    }

    /** The inline title, or the quest's translation key with its prettified file name as the fallback. */
    private static Component parseTitle(ParseContext context, JsonObject json) {
        Identifier id = context.quest();
        Component title = context.translatableText(json, "title", ParseContext.langKey("quest", id, "title"));
        if (title == null) {
            title = Component.translatableWithFallback(ParseContext.langKey("quest", id, "title"), ParseContext.prettify(id.getPath()));
        }
        return title;
    }

    /** {@code [x, y]} or {@code {x, y}}. */
    private static float[] parsePosition(JsonElement position) {
        if (position.isJsonArray()) {
            JsonArray array = position.getAsJsonArray();
            return new float[]{array.get(0).getAsFloat(), array.get(1).getAsFloat()};
        }
        JsonObject object = position.getAsJsonObject();
        return new float[]{GsonHelper.getAsFloat(object, "x", 0), GsonHelper.getAsFloat(object, "y", 0)};
    }

    /** {@code requires}, one requirement or a list; {@code requirement_state} sets the state they default to. */
    private static List<Requirement> parseRequires(Identifier id, JsonObject json) {
        Requirement.State defaultState = json.has("requirement_state")
                ? FieldException.at("requirement_state", () -> Requirement.State.parse("requirement_state", GsonHelper.getAsString(json, "requirement_state")))
                : Requirement.State.COMPLETED;
        List<Requirement> requires = new ArrayList<>();
        if (!json.has("requires")) {
            return requires;
        }
        JsonElement element = json.get("requires");
        if (element.isJsonArray()) {
            JsonArray array = element.getAsJsonArray();
            for (int i = 0; i < array.size(); i++) {
                JsonElement required = array.get(i);
                requires.add(FieldException.at("requires[" + i + "]", () -> BookParser.parseRequirement(id, required, defaultState)));
            }
        } else {
            requires.add(FieldException.at("requires", () -> BookParser.parseRequirement(id, element, defaultState)));
        }
        return requires;
    }

    /** Former ids of the quest, one or a list, so references to them keep working after a rename. */
    private static List<Identifier> parseAliases(Identifier id, JsonObject json) {
        List<Identifier> aliases = new ArrayList<>();
        if (!json.has("aliases")) {
            return aliases;
        }
        JsonElement element = json.get("aliases");
        if (element.isJsonArray()) {
            JsonArray array = element.getAsJsonArray();
            for (int i = 0; i < array.size(); i++) {
                JsonElement alias = array.get(i);
                aliases.add(FieldException.at("aliases[" + i + "]", () -> BookParser.resolveReference(id, alias.getAsString())));
            }
        } else {
            aliases.add(FieldException.at("aliases", () -> BookParser.resolveReference(id, element.getAsString())));
        }
        return aliases;
    }

    /** One tag or a list; tags are trimmed and lower-cased, and empty ones are dropped. */
    private static Set<String> parseTags(JsonObject json) {
        Set<String> tags = new LinkedHashSet<>();
        if (!json.has("tags")) {
            return tags;
        }
        JsonElement element = json.get("tags");
        if (element.isJsonArray()) {
            for (JsonElement tag : element.getAsJsonArray()) {
                addTag(tags, tag.getAsString());
            }
        } else {
            addTag(tags, element.getAsString());
        }
        return tags;
    }

    private static void addTag(Set<String> tags, String raw) {
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        if (!normalized.isEmpty()) {
            tags.add(normalized);
        }
    }

    private static List<Objective> parseObjectives(ParseContext context, JsonObject json) {
        List<Objective> objectives = new ArrayList<>();
        if (!json.has("objectives")) {
            return objectives;
        }
        Set<String> objectiveIds = new HashSet<>();
        JsonArray array = GsonHelper.getAsJsonArray(json, "objectives");
        for (int i = 0; i < array.size(); i++) {
            int index = i;
            Objective objective = FieldException.at("objectives[" + i + "]",
                    () -> ObjectiveParser.parse(context.at("objectives[" + index + "]"),
                            GsonHelper.convertToJsonObject(array.get(index), "objective"), index));
            if (!objectiveIds.add(objective.id())) {
                throw new FieldException("objectives[" + i + "].id", "Duplicate objective id '" + objective.id() + "'");
            }
            objectives.add(objective);
        }
        return objectives;
    }

    private static List<Reward> parseRewards(ParseContext context, JsonObject json) {
        List<Reward> rewards = new ArrayList<>();
        if (!json.has("rewards")) {
            return rewards;
        }
        JsonArray array = GsonHelper.getAsJsonArray(json, "rewards");
        for (int i = 0; i < array.size(); i++) {
            JsonElement element = array.get(i);
            String key = BookParser.rewardKey(context.quest(), i);
            String field = "rewards[" + i + "]";
            rewards.add(FieldException.at(field,
                    () -> RewardTypes.parse(context.at(field), GsonHelper.convertToJsonObject(element, "reward"), key)));
        }
        return rewards;
    }

    /** Rewards given silently on completion; a choice needs the player, so it is not allowed here. */
    private static List<Reward> parseOnComplete(ParseContext context, JsonObject json) {
        List<Reward> onComplete = new ArrayList<>();
        if (!json.has("on_complete")) {
            return onComplete;
        }
        JsonArray array = GsonHelper.getAsJsonArray(json, "on_complete");
        for (int i = 0; i < array.size(); i++) {
            JsonElement element = array.get(i);
            String field = "on_complete[" + i + "]";
            Reward action = FieldException.at(field,
                    () -> RewardTypes.parse(context.at(field), GsonHelper.convertToJsonObject(element, "on_complete action")));
            if (action instanceof ChoiceReward) {
                throw new FieldException(field, "'on_complete' actions cannot contain choice rewards");
            }
            onComplete.add(action);
        }
        return onComplete;
    }

    /** Arc conditions the quest also needs to unlock, under {@code conditions} or {@code condition}. */
    private static List<ICondition> parseConditions(Identifier id, JsonObject json) {
        if (!json.has("conditions") && !json.has("condition")) {
            return List.of();
        }
        return FieldException.at(json.has("conditions") ? "conditions" : "condition", () -> ObjectiveTypes.parseArcConditions(id, json));
    }

    /** Until this many objectives are done, only that many are shown; 0 shows them all. */
    private static int parseRevealAfterObjectives(JsonObject json) {
        int revealAfterObjectives = GsonHelper.getAsInt(json, "reveal_after_objectives", 0);
        if (revealAfterObjectives < 0) {
            throw new JsonParseException("'reveal_after_objectives' must be 0 or more");
        }
        return revealAfterObjectives;
    }

    private static @Nullable String parseExclusiveGroup(JsonObject json) {
        if (!json.has("exclusive_group")) {
            return null;
        }
        String rawGroup = GsonHelper.getAsString(json, "exclusive_group").trim();
        return rawGroup.isEmpty() ? null : rawGroup;
    }

    private void warnAboutIneffectiveSettings(Quest quest, int objectiveCount) {
        Identifier id = quest.id();
        int revealAfterObjectives = quest.revealAfterObjectives();
        if (revealAfterObjectives >= objectiveCount && revealAfterObjectives > 0) {
            problems.add(new BookProblem(id, false, "reveal_after_objectives is " + revealAfterObjectives + " but the quest only has "
                    + objectiveCount + " objective(s); nothing is hidden", "reveal_after_objectives"));
        }
        if (quest.placeholder() && quest.visibility() == Visibility.NEVER) {
            problems.add(new BookProblem(id, false, "placeholder has no effect on a quest that is never visible", "placeholder"));
        }
        if (quest.claim().isAutomatic() && quest.hasChoiceReward()) {
            problems.add(new BookProblem(id, false, "Quest has a choice reward; automatic claiming will wait for the player to choose", "claim"));
        }
    }
}
