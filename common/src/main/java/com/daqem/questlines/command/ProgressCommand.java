package com.daqem.questlines.command;

import com.daqem.questlines.api.QuestlinesPermissions;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.Questline;
import com.daqem.questlines.book.objective.Objective;
import com.daqem.questlines.engine.QuestEngine;
import com.daqem.questlines.engine.AdminChanges;
import com.daqem.questlines.engine.QuestStates;
import com.daqem.questlines.progress.PlayerQuestData;
import com.daqem.questlines.progress.QuestProgress;
import com.daqem.questlines.progress.QuestState;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.Dynamic2CommandExceptionType;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

import java.util.Collection;
import java.util.List;
import java.util.stream.Stream;

import static com.daqem.questlines.command.QuestlinesCommand.QUESTS;
import static com.daqem.questlines.command.QuestlinesCommand.requireQuest;
import static com.daqem.questlines.command.QuestlinesCommand.text;

/**
 * {@code /questlines progress <targets> get|set|complete|reset <quest|questline|all> [objective] [value]}: reads and
 * changes the quest progress of players.
 */
final class ProgressCommand {

    private static final DynamicCommandExceptionType UNKNOWN_TARGET =
            new DynamicCommandExceptionType(id -> text("unknown_target", "Unknown quest or questline: %s", String.valueOf(id)));
    private static final Dynamic2CommandExceptionType UNKNOWN_OBJECTIVE =
            new Dynamic2CommandExceptionType((quest, obj) -> text("unknown_objective", "Unknown objective '%s' on quest %s", String.valueOf(obj), String.valueOf(quest)));

    private static final SuggestionProvider<CommandSourceStack> QUESTS_AND_LINES = SuggestionProviders.serverOnly((server, context, builder) -> {
        QuestBook book = QuestBook.get();
        Stream<Identifier> ids = Stream.concat(
                book.quests().stream().map(Quest::id),
                book.questlines().stream().map(Questline::id)
        );
        return SuggestionContext.suggestResource(ids, builder);
    });

    private static final SuggestionProvider<CommandSourceStack> OBJECTIVES = SuggestionProviders.serverOnly((server, context, builder) -> {
        Identifier questId;
        try {
            questId = IdentifierArgument.getId(context, "target");
        } catch (IllegalArgumentException targetNotTypedYet) {
            return builder.buildFuture();
        }
        Quest quest = QuestBook.get().quest(questId);
        return quest == null
                ? builder.buildFuture()
                : SuggestionContext.suggest(quest.objectives().stream().map(Objective::id), builder);
    });

    private ProgressCommand() {
    }

    static LiteralArgumentBuilder<CommandSourceStack> build() {
        return Commands.literal("progress")
                .requires(QuestlinesPermissions.PROGRESS.require())
                .then(Commands.argument("targets", EntityArgument.players())
                        .then(get())
                        .then(set())
                        .then(complete())
                        .then(reset()));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> get() {
        return Commands.literal("get")
                .then(Commands.literal("all")
                        .executes(ProgressCommand::getAll))
                .then(Commands.argument("target", IdentifierArgument.id())
                        .suggests(QUESTS_AND_LINES)
                        .executes(ProgressCommand::getTarget)
                        .then(Commands.argument("objective", StringArgument.word())
                                .suggests(OBJECTIVES)
                                .executes(ProgressCommand::getObjective)));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> set() {
        return Commands.literal("set")
                .then(Commands.argument("target", IdentifierArgument.id())
                        .suggests(QUESTS)
                        .then(Commands.argument("objective", StringArgument.word())
                                .suggests(OBJECTIVES)
                                .then(Commands.argument("value", IntegerArgument.integer(0))
                                        .executes(ProgressCommand::setObjective))));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> complete() {
        return Commands.literal("complete")
                .then(Commands.literal("all")
                        .executes(ProgressCommand::completeAll))
                .then(Commands.argument("target", IdentifierArgument.id())
                        .suggests(QUESTS_AND_LINES)
                        .executes(ProgressCommand::completeTarget)
                        .then(Commands.argument("objective", StringArgument.word())
                                .suggests(OBJECTIVES)
                                .executes(ProgressCommand::completeObjective)));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> reset() {
        return Commands.literal("reset")
                .then(Commands.literal("all")
                        .executes(ProgressCommand::resetAll))
                .then(Commands.argument("target", IdentifierArgument.id())
                        .suggests(QUESTS_AND_LINES)
                        .executes(ProgressCommand::resetTarget)
                        .then(Commands.argument("objective", StringArgument.word())
                                .suggests(OBJECTIVES)
                                .executes(ProgressCommand::resetObjective)));
    }

    private static Objective requireObjective(CommandContext<CommandSourceStack> context, Quest quest) throws CommandSyntaxException {
        String objectiveId = StringArgument.getString(context, "objective");
        Objective objective = quest.objective(objectiveId);
        if (objective == null) {
            throw UNKNOWN_OBJECTIVE.create(quest.id(), objectiveId);
        }
        return objective;
    }

    private static int completedCount(PlayerQuestData data, Collection<Quest> quests) {
        int done = 0;
        for (Quest quest : quests) {
            if (QuestStates.isCompleted(data, quest.id())) {
                done++;
            }
        }
        return done;
    }

    // ------------------------------------------------------------------ get

    private static int getAll(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        Collection<ServerPlayer> targets = EntityArgument.getPlayers(context, "targets");
        QuestBook book = QuestBook.get();
        int total = book.quests().size();
        int totalDone = 0;
        for (ServerPlayer player : targets) {
            int playerDone = completedCount(QuestEngine.data(player), book.quests());
            totalDone += playerDone;
            context.getSource().sendSuccess(() -> text("get_all", "%s: %s/%s quests completed",
                    player.getName().getString(), playerDone, total), false);
        }
        return totalDone;
    }

    private static int getTarget(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        Identifier id = IdentifierArgument.getId(context, "target");
        QuestBook book = QuestBook.get();
        Collection<ServerPlayer> targets = EntityArgument.getPlayers(context, "targets");
        Quest quest = book.quest(id);
        if (quest != null) {
            return getQuest(context, book, targets, quest);
        }
        Questline line = book.questline(id);
        if (line != null) {
            return getQuestline(context, book, targets, line);
        }
        throw UNKNOWN_TARGET.create(id);
    }

    /** Each player's state and finished objectives of one quest; returns how many players are done with it. */
    private static int getQuest(CommandContext<CommandSourceStack> context, QuestBook book, Collection<ServerPlayer> targets, Quest quest) {
        int completedPlayers = 0;
        for (ServerPlayer player : targets) {
            PlayerQuestData data = QuestEngine.data(player);
            QuestState state = QuestStates.state(book, data, quest);
            if (state.isDone()) {
                completedPlayers++;
            }
            QuestProgress progress = data.get(quest.id());
            int objDone = 0;
            for (Objective objective : quest.objectives()) {
                if (progress.count(objective.id()) >= objective.count()) {
                    objDone++;
                }
            }
            int doneObjectives = objDone;
            int objTotal = quest.objectives().size();
            context.getSource().sendSuccess(() -> text("get_quest", "%s: %s is %s (%s/%s objectives)",
                    player.getName().getString(), quest.id().toString(), state.name(), doneObjectives, objTotal), false);
        }
        return completedPlayers;
    }

    /** Each player's completed quests of one questline; returns the sum over all players. */
    private static int getQuestline(CommandContext<CommandSourceStack> context, QuestBook book, Collection<ServerPlayer> targets, Questline line) {
        List<Quest> quests = book.questsIn(line.id());
        int totalDone = 0;
        for (ServerPlayer player : targets) {
            int playerDone = completedCount(QuestEngine.data(player), quests);
            totalDone += playerDone;
            context.getSource().sendSuccess(() -> text("get_questline", "%s: questline %s (%s/%s quests completed)",
                    player.getName().getString(), line.id().toString(), playerDone, quests.size()), false);
        }
        return totalDone;
    }

    private static int getObjective(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        Quest quest = requireQuest(context, "target");
        Objective objective = requireObjective(context, quest);
        Collection<ServerPlayer> targets = EntityArgument.getPlayers(context, "targets");
        int sum = 0;
        for (ServerPlayer player : targets) {
            int playerCount = QuestEngine.data(player).get(quest.id()).count(objective.id());
            sum += playerCount;
            context.getSource().sendSuccess(() -> text("get_objective", "%s: %s/%s = %s/%s",
                    player.getName().getString(), quest.id().toString(), objective.id(), playerCount, objective.count()), false);
        }
        return sum;
    }

    // ------------------------------------------------------------------ set, complete, reset

    private static int setObjective(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        Quest quest = requireQuest(context, "target");
        Objective objective = requireObjective(context, quest);
        int value = IntegerArgument.getInteger(context, "value");
        int changed = setProgress(context, quest, objective, value);
        int clamped = Math.clamp(value, 0, objective.count());
        context.getSource().sendSuccess(() -> text("set_objective", "Set %s/%s to %s for %s player(s)",
                quest.id().toString(), objective.id(), clamped, changed), true);
        return changed;
    }

    /** Sets one objective of every target to {@code value}; returns how many players changed. */
    private static int setProgress(CommandContext<CommandSourceStack> context, Quest quest, Objective objective, int value)
            throws CommandSyntaxException {
        int changed = 0;
        for (ServerPlayer target : EntityArgument.getPlayers(context, "targets")) {
            if (AdminChanges.setProgress(target, quest.id(), objective.id(), value)) {
                changed++;
            }
        }
        return changed;
    }

    private static int completeTarget(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        Identifier id = IdentifierArgument.getId(context, "target");
        QuestBook book = QuestBook.get();
        Collection<ServerPlayer> targets = EntityArgument.getPlayers(context, "targets");
        if (book.quest(id) != null) {
            int changed = 0;
            for (ServerPlayer target : targets) {
                if (AdminChanges.forceComplete(target, id)) {
                    changed++;
                }
            }
            int result = changed;
            context.getSource().sendSuccess(() -> text("completed", "Completed %s for %s player(s)", id.toString(), result), true);
            return changed;
        }
        if (book.questline(id) != null) {
            int total = 0;
            for (ServerPlayer target : targets) {
                total += AdminChanges.completeQuestline(target, id);
            }
            int result = total;
            context.getSource().sendSuccess(() -> text("completed_questline", "Completed questline %s (%s quest(s)) for %s player(s)",
                    id.toString(), result, targets.size()), true);
            return total;
        }
        throw UNKNOWN_TARGET.create(id);
    }

    private static int completeObjective(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        Quest quest = requireQuest(context, "target");
        Objective objective = requireObjective(context, quest);
        int changed = setProgress(context, quest, objective, objective.count());
        context.getSource().sendSuccess(() -> text("completed_objective", "Completed objective %s/%s for %s player(s)",
                quest.id().toString(), objective.id(), changed), true);
        return changed;
    }

    private static int completeAll(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        Collection<ServerPlayer> targets = EntityArgument.getPlayers(context, "targets");
        int total = 0;
        for (ServerPlayer target : targets) {
            total += AdminChanges.completeAll(target);
        }
        int result = total;
        context.getSource().sendSuccess(() -> text("completed_all", "Completed all quests (%s total) for %s player(s)",
                result, targets.size()), true);
        return total;
    }

    private static int resetTarget(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        Identifier id = IdentifierArgument.getId(context, "target");
        QuestBook book = QuestBook.get();
        Collection<ServerPlayer> targets = EntityArgument.getPlayers(context, "targets");
        if (book.quest(id) != null) {
            for (ServerPlayer target : targets) {
                AdminChanges.reset(target, id);
            }
            context.getSource().sendSuccess(() -> text("reset", "Reset %s for %s player(s)", id.toString(), targets.size()), true);
            return targets.size();
        }
        if (book.questline(id) != null) {
            int total = 0;
            for (ServerPlayer target : targets) {
                total += AdminChanges.resetQuestline(target, id);
            }
            context.getSource().sendSuccess(() -> text("reset_questline", "Reset questline %s for %s player(s)",
                    id.toString(), targets.size()), true);
            return total;
        }
        throw UNKNOWN_TARGET.create(id);
    }

    private static int resetObjective(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        Quest quest = requireQuest(context, "target");
        Objective objective = requireObjective(context, quest);
        int changed = setProgress(context, quest, objective, 0);
        context.getSource().sendSuccess(() -> text("reset_objective", "Reset objective %s/%s for %s player(s)",
                quest.id().toString(), objective.id(), changed), true);
        return changed;
    }

    private static int resetAll(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        Collection<ServerPlayer> targets = EntityArgument.getPlayers(context, "targets");
        for (ServerPlayer target : targets) {
            AdminChanges.resetAll(target);
        }
        context.getSource().sendSuccess(() -> text("reset_all", "Reset all quest progress for %s player(s)", targets.size()), true);
        return targets.size();
    }
}
