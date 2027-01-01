package com.daqem.questlines.book.parse;

import com.daqem.questlines.book.BookProblem;
import com.daqem.questlines.book.Category;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.Questline;
import com.daqem.questlines.book.Requirement;
import com.daqem.questlines.book.RequirementMode;
import com.daqem.questlines.book.objective.Objective;
import com.daqem.questlines.book.objective.QuestObjective;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Checks that run once every file is parsed, because they look across files: questline categories and focus quests,
 * quest aliases, requirements and the quests that objectives point at. Broken references are reported and dropped,
 * so the maps passed in are updated in place.
 */
final class BookValidator {

    private final List<BookProblem> problems;
    private final Map<Identifier, Identifier> questlineDocuments;

    /** {@code questlineDocuments} maps a questline to the file it was read from; questlines without a file have none. */
    BookValidator(List<BookProblem> problems, Map<Identifier, Identifier> questlineDocuments) {
        this.problems = problems;
        this.questlineDocuments = questlineDocuments;
    }

    /** Adds the categories questlines name but no book file declares, and drops focus quests outside the questline. */
    void validateQuestlines(Map<Identifier, Questline> questlines, Map<Identifier, Quest> quests,
                            Map<Identifier, Category> categories) {
        for (Questline line : List.copyOf(questlines.values())) {
            Identifier categoryId = line.category();
            if (categoryId != null && !categories.containsKey(categoryId)) {
                categories.put(categoryId, new Category(
                        categoryId,
                        Component.translatableWithFallback(ParseContext.langKey("category", categoryId, "title"),
                                ParseContext.prettify(categoryId.getPath())),
                        1000,
                        false));
            }
            Identifier focus = line.focus();
            if (focus != null) {
                Quest target = quests.get(focus);
                if (target == null || !target.questline().equals(line.id())) {
                    problems.add(new BookProblem(line.id(), false, "Questline focus '" + focus
                            + "' is not a quest in this questline; ignoring focus", "focus").inDocument(questlineDocuments.get(line.id())));
                    questlines.put(line.id(), new Questline(line.id(), line.title(), line.description(), line.icon(),
                            line.order(), line.category(), null, line.defaults(), line.appearance()));
                }
            }
        }
    }

    /**
     * Resolves aliases in requirements, drops requirements on unknown or invalid targets, warns about unreachable
     * {@code at_least} counts and unknown objective quests, then breaks requirement cycles.
     */
    void validateRequirements(Map<Identifier, Questline> questlines, Map<Identifier, Quest> quests) {
        Map<Identifier, Identifier> aliases = aliases(quests);
        Map<Identifier, List<Quest>> questsByLine = new HashMap<>();
        for (Quest quest : quests.values()) {
            questsByLine.computeIfAbsent(quest.questline(), id -> new ArrayList<>()).add(quest);
        }
        RequirementCheck check = new RequirementCheck(questlines, quests, questsByLine, aliases);
        for (Quest quest : List.copyOf(quests.values())) {
            List<Requirement> valid = check.validRequirements(quest);
            if (!valid.equals(quest.requires())) {
                quests.put(quest.id(), withRequires(quest, valid));
            }
            if (quest.requirementMode().kind() == RequirementMode.Kind.AT_LEAST
                    && !valid.isEmpty() && quest.requirementMode().count() > valid.size()) {
                problems.add(new BookProblem(quest.id(), false, "Quest requires at least " + quest.requirementMode().count()
                        + " requirements, but only has " + valid.size() + "; it will never unlock", "requirement_mode"));
            }
            checkObjectiveQuests(quest, quests, aliases);
        }
        new RequirementCycles(quests, questsByLine, problems).breakAll();
    }

    /** Alias to quest id; aliases that collide with a quest id or an earlier alias are reported and ignored. */
    private Map<Identifier, Identifier> aliases(Map<Identifier, Quest> quests) {
        Map<Identifier, Identifier> aliasMap = new HashMap<>();
        for (Quest quest : quests.values()) {
            for (int i = 0; i < quest.aliases().size(); i++) {
                Identifier alias = quest.aliases().get(i);
                String field = "aliases[" + i + "]";
                if (quests.containsKey(alias)) {
                    problems.add(new BookProblem(quest.id(), false, "Alias '" + alias + "' collides with an existing quest id", field));
                } else if (aliasMap.containsKey(alias)) {
                    problems.add(new BookProblem(quest.id(), false, "Duplicate alias '" + alias + "' (already claimed by " + aliasMap.get(alias) + ")", field));
                } else {
                    aliasMap.put(alias, quest.id());
                }
            }
        }
        return aliasMap;
    }

    private void checkObjectiveQuests(Quest quest, Map<Identifier, Quest> quests, Map<Identifier, Identifier> aliases) {
        for (int index = 0; index < quest.objectives().size(); index++) {
            Objective objective = quest.objectives().get(index);
            if (objective instanceof QuestObjective questObjective) {
                Identifier target = aliases.getOrDefault(questObjective.targetQuest(), questObjective.targetQuest());
                if (!quests.containsKey(target)) {
                    problems.add(new BookProblem(quest.id(), false, "Objective '" + objective.id()
                            + "' references unknown quest '" + questObjective.targetQuest() + "'", "objectives[" + index + "].quest"));
                }
            }
        }
    }

    /** Checks the requirements of one quest against the whole book. */
    private final class RequirementCheck {

        private final Map<Identifier, Questline> questlines;
        private final Map<Identifier, Quest> quests;
        private final Map<Identifier, List<Quest>> questsByLine;
        private final Map<Identifier, Identifier> aliases;

        RequirementCheck(Map<Identifier, Questline> questlines, Map<Identifier, Quest> quests,
                         Map<Identifier, List<Quest>> questsByLine, Map<Identifier, Identifier> aliases) {
            this.questlines = questlines;
            this.quests = quests;
            this.questsByLine = questsByLine;
            this.aliases = aliases;
        }

        /** The requirements of {@code quest} with aliases resolved, leaving out (and reporting) the broken ones. */
        List<Requirement> validRequirements(Quest quest) {
            List<Requirement> valid = new ArrayList<>();
            for (int index = 0; index < quest.requires().size(); index++) {
                Requirement req = resolveAlias(quest.requires().get(index));
                String field = "requires[" + index + "]";
                boolean ok = switch (req.kind()) {
                    case QUEST -> checkQuest(quest, req, field);
                    case OBJECTIVE -> checkObjective(quest, req, field);
                    case QUESTLINE -> checkQuestline(quest, req, field);
                };
                if (ok) {
                    valid.add(req);
                }
            }
            return valid;
        }

        /** Points a quest or objective requirement on an alias at the quest that claims the alias. */
        private Requirement resolveAlias(Requirement req) {
            if (req.kind() == Requirement.Kind.QUESTLINE) {
                return req;
            }
            Identifier resolved = aliases.getOrDefault(req.target(), req.target());
            if (resolved.equals(req.target())) {
                return req;
            }
            return req.kind() == Requirement.Kind.QUEST
                    ? Requirement.quest(resolved, req.state())
                    : Requirement.objective(resolved, req.objective(), req.state());
        }

        private boolean checkQuest(Quest quest, Requirement req, String field) {
            if (req.target().equals(quest.id())) {
                problems.add(new BookProblem(quest.id(), true, "Quest requires itself", field));
                return false;
            }
            if (!quests.containsKey(req.target())) {
                problems.add(new BookProblem(quest.id(), true, "Requires unknown quest '" + req.target() + "'; the requirement is ignored", field));
                return false;
            }
            return true;
        }

        private boolean checkObjective(Quest quest, Requirement req, String field) {
            if (req.target().equals(quest.id())) {
                problems.add(new BookProblem(quest.id(), true, "Quest requires its own objective '" + req.objective() + "'", field));
                return false;
            }
            Quest targetQuest = quests.get(req.target());
            if (targetQuest == null) {
                problems.add(new BookProblem(quest.id(), true, "Requires unknown quest '" + req.target() + "'; the requirement is ignored", field));
                return false;
            }
            if (targetQuest.objective(req.objective()) == null) {
                problems.add(new BookProblem(quest.id(), true, "Requires unknown objective '" + req.objective()
                        + "' on quest '" + req.target() + "'; the requirement is ignored", field));
                return false;
            }
            return true;
        }

        private boolean checkQuestline(Quest quest, Requirement req, String field) {
            if (!questlines.containsKey(req.target())) {
                problems.add(new BookProblem(quest.id(), true, "Requires unknown questline '" + req.target() + "'; the requirement is ignored", field));
                return false;
            }
            if (req.target().equals(quest.questline()) && !quest.optional()) {
                problems.add(new BookProblem(quest.id(), true, "Quest requires its own questline '" + req.target() + "'", field));
                return false;
            }
            if (questsByLine.getOrDefault(req.target(), List.of()).isEmpty()) {
                problems.add(new BookProblem(quest.id(), false, "Requires empty questline '" + req.target() + "'", field));
            }
            return true;
        }
    }

    /** {@code quest} with its requirements replaced. */
    static Quest withRequires(Quest quest, List<Requirement> requires) {
        return new Quest(quest.id(), quest.questline(), quest.title(), quest.subtitle(), quest.description(),
                quest.completionText(), quest.icon(), quest.x(), quest.y(), quest.size(), quest.shape(),
                List.copyOf(requires), quest.requirementMode(), quest.conditions(), quest.exclusiveGroup(), quest.accept(),
                quest.progressBeforeUnlock(), quest.objectivesOrder(), quest.visibility(),
                quest.hideDetailsUntilUnlocked(), quest.optional(), quest.claim(), quest.aliases(), quest.tags(),
                quest.objectives(), quest.rewards(), quest.onComplete(), quest.timing(), quest.scope(),
                quest.revealAfterObjectives(), quest.placeholder(), quest.waypoint());
    }
}
