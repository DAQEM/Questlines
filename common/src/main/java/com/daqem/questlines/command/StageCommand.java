package com.daqem.questlines.command;

import com.daqem.questlines.api.QuestlinesPermissions;
import com.daqem.questlines.engine.Stages;
import com.daqem.questlines.team.Teams;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.TreeSet;

import static com.daqem.questlines.command.QuestlinesCommand.text;

/**
 * {@code /questlines stage server|team <member>|<targets> list|add|remove [stage]}: reads and changes the stages of
 * the server, of a player's team or of players.
 */
final class StageCommand {

    private static final DynamicCommandExceptionType INVALID_STAGE =
            new DynamicCommandExceptionType(stage -> text("invalid_stage", "Invalid stage '%s': use lowercase letters, digits and _ . : / -", String.valueOf(stage)));

    /** Changes stages of one scope; {@code add} is false for remove. */
    @FunctionalInterface
    private interface StageChange {
        int run(CommandContext<CommandSourceStack> context, boolean add) throws CommandSyntaxException;
    }

    private StageCommand() {
    }

    static LiteralArgumentBuilder<CommandSourceStack> build() {
        return Commands.literal("stage")
                .requires(QuestlinesPermissions.STAGE.require())
                .then(addAndRemove(Commands.literal("server")
                        .then(Commands.literal("list").executes(c -> listStages(c.getSource(), null))), StageCommand::setServerStage))
                .then(Commands.literal("team").then(addAndRemove(Commands.argument("member", EntityArgument.player())
                        .then(Commands.literal("list").executes(c -> listTeamStages(c.getSource(), EntityArgument.getPlayer(c, "member")))),
                        StageCommand::setTeamStage)))
                .then(addAndRemove(Commands.argument("targets", EntityArgument.players())
                        .then(Commands.literal("list")
                                .executes(c -> listStages(c.getSource(), EntityArgument.getPlayers(c, "targets")))), StageCommand::setStage));
    }

    /** Adds {@code add <stage>} and {@code remove <stage>} under {@code scope}. */
    private static <T extends ArgumentBuilder<CommandSourceStack, T>> T addAndRemove(T scope, StageChange change) {
        return scope
                .then(Commands.literal("add").then(Commands.argument("stage", StringArgument.greedyString())
                        .executes(c -> change.run(c, true))))
                .then(Commands.literal("remove").then(Commands.argument("stage", StringArgument.greedyString())
                        .executes(c -> change.run(c, false))));
    }

    private static String stageArgument(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        String stage = StringArgument.getString(context, "stage").trim();
        if (!Stages.isValid(stage)) {
            throw INVALID_STAGE.create(stage);
        }
        return stage;
    }

    private static int setStage(CommandContext<CommandSourceStack> context, boolean add) throws CommandSyntaxException {
        String stage = stageArgument(context);
        int changed = 0;
        for (ServerPlayer player : EntityArgument.getPlayers(context, "targets")) {
            if (Stages.set(player, stage, add)) {
                changed++;
            }
        }
        int count = changed;
        context.getSource().sendSuccess(() -> text(add ? "stage.added" : "stage.removed",
                add ? "Added stage %s to %s player(s)" : "Removed stage %s from %s player(s)", stage, count), true);
        return count;
    }

    private static int setServerStage(CommandContext<CommandSourceStack> context, boolean add) throws CommandSyntaxException {
        String stage = stageArgument(context);
        boolean changed = Stages.setServer(context.getSource().getServer(), stage, add);
        context.getSource().sendSuccess(() -> text(add ? "stage.server_added" : "stage.server_removed",
                add ? "Added server stage %s" : "Removed server stage %s", stage), true);
        return changed ? 1 : 0;
    }

    private static int setTeamStage(CommandContext<CommandSourceStack> context, boolean add) throws CommandSyntaxException {
        String stage = stageArgument(context);
        ServerPlayer member = EntityArgument.getPlayer(context, "member");
        boolean changed = Stages.setTeam(member, stage, add);
        context.getSource().sendSuccess(() -> text(add ? "stage.team_added" : "stage.team_removed",
                add ? "Added stage %s to the team of %s" : "Removed stage %s from the team of %s", stage, member.getDisplayName()), true);
        return changed ? 1 : 0;
    }

    private static int listTeamStages(CommandSourceStack source, ServerPlayer member) {
        String team = Teams.team(member);
        if (team == null) {
            source.sendFailure(text("stage.no_team", "%s is not in a team", member.getDisplayName()));
            return 0;
        }
        var stages = Stages.team(source.getServer(), team);
        source.sendSuccess(() -> text("stage.team_list", "Stages of team %s (%s): %s", team, stages.size(), String.join(", ", stages)), false);
        return stages.size();
    }

    /** Server stages when {@code players} is null, else the stages of each player. */
    private static int listStages(CommandSourceStack source, @Nullable Collection<ServerPlayer> players) {
        if (players == null) {
            var stages = Stages.server(source.getServer());
            source.sendSuccess(() -> text("stage.server_list", "Server stages (%s): %s", stages.size(), String.join(", ", stages)), false);
            return stages.size();
        }
        int total = 0;
        for (ServerPlayer player : players) {
            var stages = Stages.player(player);
            total += stages.size();
            source.sendSuccess(() -> text("stage.list", "Stages of %s (%s): %s", player.getDisplayName(), stages.size(),
                    String.join(", ", new TreeSet<>(stages))), false);
        }
        return total;
    }
}
