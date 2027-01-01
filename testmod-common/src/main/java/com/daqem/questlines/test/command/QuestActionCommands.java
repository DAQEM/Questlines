package com.daqem.questlines.test.command;

import com.daqem.questlines.api.QuestlinesApi;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.reward.ChoiceReward;
import com.daqem.questlines.book.reward.CrateReward;
import com.daqem.questlines.book.reward.Reward;
import com.daqem.questlines.book.reward.RewardTable;
import com.daqem.questlines.engine.QuestEngine;
import com.daqem.questlines.engine.QuestRewards;
import com.daqem.questlines.engine.RewardInbox;
import com.daqem.questlines.engine.QuestStates;
import com.daqem.questlines.progress.QuestState;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.daqem.questlines.test.command.QuestlinesTestCommand.quest;

/**
 * Presses the quest book's buttons for a player and drives progress through the API: {@code submit}, {@code accept},
 * {@code claim [choice]}, {@code crate}, {@code api_add} and {@code claim_inbox}.
 */
final class QuestActionCommands {

    private QuestActionCommands() {
    }

    static LiteralArgumentBuilder<CommandSourceStack> submit() {
        return Commands.literal("submit")
                .then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("quest", IdentifierArgument.id())
                                .then(Commands.argument("objective", StringArgument.word())
                                        .executes(QuestActionCommands::submit))));
    }

    static LiteralArgumentBuilder<CommandSourceStack> accept() {
        return Commands.literal("accept")
                .then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("quest", IdentifierArgument.id())
                                .executes(QuestActionCommands::accept)));
    }

    static LiteralArgumentBuilder<CommandSourceStack> claim() {
        return Commands.literal("claim")
                .then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("quest", IdentifierArgument.id())
                                .executes(QuestActionCommands::claim)
                                .then(Commands.argument("choice", IntegerArgument.integer(0))
                                        .executes(QuestActionCommands::claimChoice))));
    }

    static LiteralArgumentBuilder<CommandSourceStack> crate() {
        return Commands.literal("crate")
                .then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("table", IdentifierArgument.id())
                                .executes(QuestActionCommands::crate)));
    }

    static LiteralArgumentBuilder<CommandSourceStack> apiAdd() {
        return Commands.literal("api_add")
                .then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("quest", IdentifierArgument.id())
                                .then(Commands.argument("objective", StringArgument.word())
                                        .then(Commands.argument("amount", IntegerArgument.integer(1))
                                                .executes(QuestActionCommands::apiAdd)))));
    }

    static LiteralArgumentBuilder<CommandSourceStack> claimInbox() {
        return Commands.literal("claim_inbox")
                .then(Commands.argument("player", EntityArgument.player())
                        .executes(QuestActionCommands::claimInbox));
    }

    private static int submit(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(context, "player");
        Quest quest = quest(context);
        String objective = StringArgument.getString(context, "objective");
        QuestEngine.submit(player, quest.id(), objective);
        int count = QuestEngine.data(player).get(quest.id()).count(objective);
        context.getSource().sendSuccess(() -> Component.literal(quest.id() + "/" + objective + " submitted count=" + count), false);
        return count;
    }

    private static int accept(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(context, "player");
        Quest quest = quest(context);
        boolean ok = QuestEngine.accept(player, quest.id());
        QuestState state = QuestStates.state(QuestBook.get(), QuestEngine.data(player), quest);
        context.getSource().sendSuccess(() -> Component.literal(quest.id() + " accepted=" + ok + " state=" + state.name()), false);
        return ok ? 1 : 0;
    }

    private static int claim(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(context, "player");
        Quest quest = quest(context);
        QuestRewards.claim(player, quest.id(), Map.of());
        return claimed(context, player, quest);
    }

    /** Claims with {@code choice} picked for every choice reward of the quest. */
    private static int claimChoice(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(context, "player");
        Quest quest = quest(context);
        int choice = IntegerArgument.getInteger(context, "choice");
        Map<Integer, Integer> choices = new HashMap<>();
        List<Reward> rewards = quest.rewards();
        for (int i = 0; i < rewards.size(); i++) {
            if (rewards.get(i) instanceof ChoiceReward) {
                choices.put(i, choice);
            }
        }
        QuestRewards.claim(player, quest.id(), choices);
        return claimed(context, player, quest);
    }

    /** Prints and returns the quest's state after a claim. */
    private static int claimed(CommandContext<CommandSourceStack> context, ServerPlayer player, Quest quest) {
        QuestState state = QuestStates.state(QuestBook.get(), QuestEngine.data(player), quest);
        context.getSource().sendSuccess(() -> Component.literal(quest.id() + " claimed state=" + state.name()), false);
        return state.ordinal();
    }

    /** Gives one Reward Crate of a reward table the way a {@code crate} reward does, styled by the table's look. */
    private static int crate(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(context, "player");
        Identifier id = IdentifierArgument.getId(context, "table");
        RewardTable table = QuestBook.get().rewardTable(id);
        if (table == null) {
            context.getSource().sendFailure(Component.literal("Unknown reward table: " + id));
            return 0;
        }
        new CrateReward(null, null, table, 1).grant(player);
        context.getSource().sendSuccess(() -> Component.literal("crate=" + id), false);
        return 1;
    }

    private static int apiAdd(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(context, "player");
        Quest quest = quest(context);
        String objective = StringArgument.getString(context, "objective");
        int amount = IntegerArgument.getInteger(context, "amount");
        QuestlinesApi.addProgress(player, quest.id(), objective, amount);
        int count = QuestlinesApi.objectiveProgress(player, quest.id(), objective);
        QuestState state = QuestlinesApi.state(player, quest.id());
        context.getSource().sendSuccess(() -> Component.literal("api count=" + count + " state=" + state.name()), false);
        return count;
    }

    private static int claimInbox(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(context, "player");
        int delivered = RewardInbox.claim(player);
        int remaining = QuestEngine.data(player).inbox().size();
        context.getSource().sendSuccess(() -> Component.literal("delivered=" + delivered + " remaining=" + remaining), false);
        return delivered;
    }
}
