package com.daqem.questlines.command;

import com.daqem.arc.api.action.ActionTrace;
import com.daqem.arc.api.action.IAction;
import com.daqem.arc.api.action.holder.IActionHolder;
import com.daqem.arc.api.condition.ConditionEvaluator;
import com.daqem.arc.api.player.ArcPlayer;
import com.daqem.questlines.api.QuestlinesPermissions;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.objective.ConditionObjective;
import com.daqem.questlines.book.objective.EventObjective;
import com.daqem.questlines.book.objective.Objective;
import com.daqem.questlines.book.objective.ObjectiveKind;
import com.daqem.questlines.engine.ObjectiveTraces;
import com.daqem.questlines.engine.QuestEngine;
import com.daqem.questlines.engine.QuestStates;
import com.daqem.questlines.integration.arc.QuestlinesArc;
import com.daqem.questlines.progress.PlayerQuestData;
import com.daqem.questlines.progress.QuestProgress;
import com.daqem.questlines.progress.QuestState;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static com.daqem.questlines.command.QuestlinesCommand.QUESTS;
import static com.daqem.questlines.command.QuestlinesCommand.requireQuest;
import static com.daqem.questlines.command.QuestlinesCommand.text;

/**
 * {@code /questlines debug objective <player> <quest>} explains why a quest's objectives do or do not progress:
 * state, conditions, Arc subscriptions and the trace of recent events. {@code debug trace <player> <quest> [seconds]}
 * starts tracing every Arc objective of a quest.
 */
final class DebugCommand {

    private DebugCommand() {
    }

    static LiteralArgumentBuilder<CommandSourceStack> build() {
        return Commands.literal("debug")
                .requires(QuestlinesPermissions.DEBUG.require())
                .then(Commands.literal("objective")
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("quest", IdentifierArgument.id())
                                        .suggests(QUESTS)
                                        .executes(DebugCommand::debugObjective))))
                .then(Commands.literal("trace")
                        .then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("quest", IdentifierArgument.id())
                                        .suggests(QUESTS)
                                        .executes(c -> debugTrace(c, ObjectiveTraces.DEFAULT_TICKS / 20))
                                        .then(Commands.argument("seconds", IntegerArgument.integer(1, 3600))
                                                .executes(c -> debugTrace(c, IntegerArgument.getInteger(c, "seconds")))))));
    }

    private static int debugObjective(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(context, "player");
        Quest quest = requireQuest(context, "quest");
        QuestBook book = QuestBook.get();
        PlayerQuestData data = QuestEngine.data(player);
        QuestState state = QuestStates.state(book, data, quest);
        QuestProgress progress = data.get(quest.id());
        CommandSourceStack source = context.getSource();

        sendHeader(source, player, book, data, quest, state);
        Set<Identifier> activeActions = activeObjectiveActions(player);
        List<Objective> objectives = quest.objectives();
        for (int i = 0; i < objectives.size(); i++) {
            sendObjective(source, player, book, data, quest, progress, i, activeActions);
        }
        return objectives.size();
    }

    /** The quest's state and whether its conditions hold, followed by the explanation of each condition. */
    private static void sendHeader(CommandSourceStack source, ServerPlayer player, QuestBook book, PlayerQuestData data,
                                   Quest quest, QuestState state) {
        boolean condsOk = quest.conditions().isEmpty() || data.isConditionsMet(quest.id())
                || ConditionObjective.areMet(player, quest.conditions());
        source.sendSuccess(() -> text("debug_header", "Debug %s for %s: state=%s canProgress=%s conditionsMet=%s",
                quest.id().toString(), player.getName().getString(), state.name(),
                QuestStates.canProgress(book, data, quest), condsOk), false);
        explain(source, ConditionObjective.evaluate(player, quest.conditions()), "  ");
    }

    /** The Arc actions the player's objectives holder currently listens to. */
    private static Set<Identifier> activeObjectiveActions(ServerPlayer player) {
        Set<Identifier> activeActions = new HashSet<>();
        if (player instanceof ArcPlayer arcPlayer) {
            for (IActionHolder holder : arcPlayer.arc$getActionHolders()) {
                if (holder.getType() == QuestlinesArc.OBJECTIVES_HOLDER) {
                    for (IAction action : holder.getActions()) {
                        activeActions.add(action.getIdentifier());
                    }
                }
            }
        }
        return activeActions;
    }

    /** One objective's line, then its condition explanations or its Arc trace. */
    private static void sendObjective(CommandSourceStack source, ServerPlayer player, QuestBook book, PlayerQuestData data,
                                      Quest quest, QuestProgress progress, int index, Set<Identifier> activeActions) {
        Objective obj = quest.objectives().get(index);
        int cur = progress.count(obj.id());
        String textLine = objectiveLine(player, book, data, quest, progress, index, activeActions);
        source.sendSuccess(() -> Component.literal(textLine).withStyle(ChatFormatting.GRAY), false);
        if (obj instanceof ConditionObjective condition) {
            explain(source, ConditionObjective.evaluate(player, condition.conditions()), "    ");
        }
        if (obj instanceof EventObjective event) {
            // Unfinished Arc objectives are traced for a while, so running the command again explains what the
            // player's events did in the meantime.
            if (cur < obj.count()) {
                ObjectiveTraces.start(player, event.action().getIdentifier(), ObjectiveTraces.DEFAULT_TICKS);
            }
            trace(source, player, event);
        }
    }

    /** {@code id [type/kind] count/needed unlocked=.. visible=..}, plus whether an event is subscribed or a state holds. */
    private static String objectiveLine(ServerPlayer player, QuestBook book, PlayerQuestData data, Quest quest,
                                        QuestProgress progress, int index, Set<Identifier> activeActions) {
        Objective obj = quest.objectives().get(index);
        boolean unlocked = QuestStates.isObjectiveUnlocked(quest, progress, index);
        boolean visible = QuestStates.isObjectiveVisible(quest, progress, index);
        StringBuilder line = new StringBuilder();
        line.append("  ").append(obj.id()).append(" [").append(obj.type()).append("/").append(obj.kind()).append("] ")
                .append(progress.count(obj.id())).append("/").append(obj.count())
                .append(" unlocked=").append(unlocked)
                .append(" visible=").append(visible);
        if (obj instanceof EventObjective event) {
            line.append(" subscribed=").append(activeActions.contains(event.action().getIdentifier()));
        } else if (obj.kind() == ObjectiveKind.STATE) {
            line.append(" live=").append(obj.evaluate(player, book, data));
        }
        return line.toString();
    }

    /** {@code /questlines debug trace <player> <quest> [seconds]}: traces every Arc objective of a quest. */
    private static int debugTrace(CommandContext<CommandSourceStack> context, int seconds) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(context, "player");
        Quest quest = requireQuest(context, "quest");
        int traced = 0;
        for (Objective objective : quest.objectives()) {
            if (objective instanceof EventObjective event) {
                ObjectiveTraces.start(player, event.action().getIdentifier(), seconds * 20);
                traced++;
            }
        }
        int count = traced;
        if (count == 0) {
            context.getSource().sendFailure(text("debug_trace_none", "%s has no Arc event objectives to trace", quest.id().toString()));
            return 0;
        }
        context.getSource().sendSuccess(() -> text("debug_trace_started",
                "Tracing %s Arc objective(s) of %s for %s for %s s; run /questlines debug objective to see the results",
                count, quest.id().toString(), player.getName().getString(), seconds), false);
        return count;
    }

    /** Prints ArcLib's trace of an event objective's action: counts, the last outcome and why it did not fire. */
    private static void trace(CommandSourceStack source, ServerPlayer player, EventObjective event) {
        Identifier action = event.action().getIdentifier();
        long seconds = (ObjectiveTraces.remaining(player, action) + 19) / 20;
        ActionTrace.Summary summary = ActionTrace.get(player, action).orElse(null);
        if (summary == null) {
            return;
        }
        source.sendSuccess(() -> text("debug_trace", "    trace: %s event(s), %s fired (%s s left)",
                summary.events(), summary.fired(), seconds).copy().withStyle(ChatFormatting.DARK_AQUA), false);
        ActionTrace.Entry last = summary.last();
        if (last != null) {
            traceLastEvent(source, player, last);
        }
    }

    /** How long ago the last event was, what came of it, and which of its rewards applied. */
    private static void traceLastEvent(CommandSourceStack source, ServerPlayer player, ActionTrace.Entry last) {
        long ago = Math.max(0, player.level().getGameTime() - last.gameTime());
        Component outcome = switch (last.outcome()) {
            case FIRED -> text("debug_trace_fired", "fired");
            case HOLDER_BLOCKED -> text("debug_trace_blocked", "blocked by its holder");
            case CONDITIONS_FAILED -> last.failedCondition() != null
                    ? text("debug_trace_failed", "conditions failed at %s", last.failedCondition().getDescription())
                    : text("debug_trace_failed_any", "conditions failed");
        };
        source.sendSuccess(() -> text("debug_trace_last", "    last event %s tick(s) ago: %s", ago, outcome)
                .copy().withStyle(last.outcome() == ActionTrace.Outcome.FIRED ? ChatFormatting.GREEN : ChatFormatting.YELLOW), false);
        if (last.outcome() == ActionTrace.Outcome.CONDITIONS_FAILED) {
            explain(source, last.conditions(), "      ");
        }
        for (ActionTrace.RewardOutcome reward : last.rewards()) {
            Component line = Component.literal("      ").append(reward.reward().getDescription())
                    .withStyle(reward.applied() ? ChatFormatting.GREEN : ChatFormatting.GRAY);
            source.sendSuccess(() -> line, false);
        }
    }

    /** Prints ArcLib's per-condition explanations, indenting nested groups. */
    private static void explain(CommandSourceStack source, ConditionEvaluator.@Nullable Result result, String indent) {
        if (result != null) {
            explain(source, result.checks(), indent);
        }
    }

    private static void explain(CommandSourceStack source, List<ConditionEvaluator.Check> checks, String indent) {
        for (ConditionEvaluator.Check check : checks) {
            Component message = Component.literal(indent).append(check.explanation())
                    .withStyle(check.passed() ? ChatFormatting.GREEN : ChatFormatting.RED);
            source.sendSuccess(() -> message, false);
            explain(source, check.children(), indent + "  ");
        }
    }
}
