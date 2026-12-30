package com.daqem.questlines.command;

import com.daqem.questlines.api.QuestlinesPermissions;
import com.daqem.questlines.engine.QuestEngine;
import com.daqem.questlines.engine.AdminChanges;
import com.daqem.questlines.engine.QuestRewards;
import com.daqem.questlines.progress.PlayerQuestData;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;

import static com.daqem.questlines.command.QuestlinesCommand.QUESTS;
import static com.daqem.questlines.command.QuestlinesCommand.requireQuest;
import static com.daqem.questlines.command.QuestlinesCommand.text;

/**
 * {@code /questlines lock <targets> status|all on|off|rewards on|off|<quest> on|off}: freezes quest progress or
 * rewards for players.
 */
final class LockCommand {

    private LockCommand() {
    }

    static LiteralArgumentBuilder<CommandSourceStack> build() {
        return Commands.literal("lock")
                .requires(QuestlinesPermissions.LOCK.require())
                .then(Commands.argument("targets", EntityArgument.players())
                        .then(Commands.literal("status").executes(LockCommand::status))
                        .then(Commands.literal("all")
                                .then(Commands.literal("on").executes(c -> lock(c, null, true)))
                                .then(Commands.literal("off").executes(c -> lock(c, null, false))))
                        .then(Commands.literal("rewards")
                                .then(Commands.literal("on").executes(c -> freeze(c, true)))
                                .then(Commands.literal("off").executes(c -> freeze(c, false))))
                        .then(Commands.argument("quest", IdentifierArgument.id())
                                .suggests(QUESTS)
                                .then(Commands.literal("on").executes(c -> lock(c, requireQuest(c, "quest").id(), true)))
                                .then(Commands.literal("off").executes(c -> lock(c, requireQuest(c, "quest").id(), false)))));
    }

    /** {@code /questlines lock <targets> all|<quest> on|off}: freezes quest progress for players. */
    private static int lock(CommandContext<CommandSourceStack> context, @Nullable Identifier quest, boolean locked) throws CommandSyntaxException {
        int changed = 0;
        Collection<ServerPlayer> targets = EntityArgument.getPlayers(context, "targets");
        for (ServerPlayer target : targets) {
            if (AdminChanges.setLocked(target, quest, locked)) {
                changed++;
            }
        }
        int result = changed;
        String what = quest == null ? "*" : quest.toString();
        context.getSource().sendSuccess(() -> text(locked ? "locked" : "unlocked",
                locked ? "Locked progress of %s for %s player(s)" : "Unlocked progress of %s for %s player(s)", what, result), true);
        return changed;
    }

    /** {@code /questlines lock <targets> rewards on|off}: freezes quest rewards for players. */
    private static int freeze(CommandContext<CommandSourceStack> context, boolean frozen) throws CommandSyntaxException {
        int changed = 0;
        Collection<ServerPlayer> targets = EntityArgument.getPlayers(context, "targets");
        for (ServerPlayer target : targets) {
            if (QuestRewards.setFrozen(target, frozen)) {
                changed++;
            }
        }
        int result = changed;
        context.getSource().sendSuccess(() -> text(frozen ? "rewards_frozen" : "rewards_unfrozen",
                frozen ? "Froze quest rewards of %s player(s)" : "Unfroze quest rewards of %s player(s)", result), true);
        return changed;
    }

    private static int status(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        int total = 0;
        for (ServerPlayer target : EntityArgument.getPlayers(context, "targets")) {
            PlayerQuestData data = QuestEngine.data(target);
            String quests = data.locked().stream().map(Identifier::toString).sorted().reduce((a, b) -> a + ", " + b).orElse("-");
            total += data.locked().size() + (data.progressLocked() ? 1 : 0) + (data.rewardsFrozen() ? 1 : 0);
            context.getSource().sendSuccess(() -> text("lock_status", "%s: all=%s rewards=%s quests=%s",
                    target.getName().getString(), data.progressLocked(), data.rewardsFrozen(), quests), false);
        }
        return total;
    }
}
