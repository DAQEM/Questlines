package com.daqem.questlines.command;

import com.daqem.questlines.api.QuestlinesPermissions;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.engine.QuestRewards;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.server.level.ServerPlayer;

import java.util.Collection;

import static com.daqem.questlines.command.QuestlinesCommand.QUESTS;
import static com.daqem.questlines.command.QuestlinesCommand.requireQuest;
import static com.daqem.questlines.command.QuestlinesCommand.text;

/**
 * {@code /questlines rewards <targets> grant|reset <quest>}: hands out a quest's rewards directly, or forgets that
 * they were claimed so they can be claimed again.
 */
final class RewardsCommand {

    private RewardsCommand() {
    }

    static LiteralArgumentBuilder<CommandSourceStack> build() {
        return Commands.literal("rewards")
                .requires(QuestlinesPermissions.REWARDS.require())
                .then(Commands.argument("targets", EntityArgument.players())
                        .then(Commands.literal("grant")
                                .then(Commands.argument("quest", IdentifierArgument.id())
                                        .suggests(QUESTS)
                                        .executes(RewardsCommand::grant)))
                        .then(Commands.literal("reset")
                                .then(Commands.argument("quest", IdentifierArgument.id())
                                        .suggests(QUESTS)
                                        .executes(RewardsCommand::reset))));
    }

    private static int grant(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        Quest quest = requireQuest(context, "quest");
        Collection<ServerPlayer> targets = EntityArgument.getPlayers(context, "targets");
        int granted = 0;
        for (ServerPlayer target : targets) {
            if (QuestRewards.grantDirect(target, quest.id())) {
                granted++;
            }
        }
        int result = granted;
        context.getSource().sendSuccess(() -> text("rewards_granted", "Granted rewards of %s to %s player(s)",
                quest.id().toString(), result), true);
        return granted;
    }

    private static int reset(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        Quest quest = requireQuest(context, "quest");
        Collection<ServerPlayer> targets = EntityArgument.getPlayers(context, "targets");
        int reset = 0;
        for (ServerPlayer target : targets) {
            if (QuestRewards.resetClaim(target, quest.id())) {
                reset++;
            }
        }
        int result = reset;
        context.getSource().sendSuccess(() -> text("rewards_reset", "Reset rewards of %s for %s player(s)",
                quest.id().toString(), result), true);
        return reset;
    }
}
