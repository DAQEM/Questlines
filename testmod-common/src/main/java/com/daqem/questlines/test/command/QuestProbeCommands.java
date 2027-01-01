package com.daqem.questlines.test.command;

import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.objective.Objective;
import com.daqem.questlines.engine.BookViews;
import com.daqem.questlines.engine.QuestEngine;
import com.daqem.questlines.engine.QuestStates;
import com.daqem.questlines.progress.QuestState;
import com.daqem.questlines.team.Teams;
import com.google.gson.JsonElement;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.JsonOps;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

import static com.daqem.questlines.test.command.QuestlinesTestCommand.quest;

/**
 * Read-only probes of the book and of a player's quest progress: {@code book}, {@code text}, {@code state},
 * {@code count}, {@code visible}, {@code leaderboard}, {@code inbox} and {@code view}.
 */
final class QuestProbeCommands {

    private QuestProbeCommands() {
    }

    static LiteralArgumentBuilder<CommandSourceStack> book() {
        return Commands.literal("book")
                .executes(QuestProbeCommands::book);
    }

    static LiteralArgumentBuilder<CommandSourceStack> text() {
        return Commands.literal("text")
                .then(Commands.argument("quest", IdentifierArgument.id())
                        .then(Commands.argument("objective", StringArgument.word())
                                .executes(QuestProbeCommands::text)));
    }

    static LiteralArgumentBuilder<CommandSourceStack> state() {
        return Commands.literal("state")
                .then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("quest", IdentifierArgument.id())
                                .executes(QuestProbeCommands::state)));
    }

    static LiteralArgumentBuilder<CommandSourceStack> count() {
        return Commands.literal("count")
                .then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("quest", IdentifierArgument.id())
                                .then(Commands.argument("objective", StringArgument.word())
                                        .executes(QuestProbeCommands::count))));
    }

    static LiteralArgumentBuilder<CommandSourceStack> visible() {
        return Commands.literal("visible")
                .then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("quest", IdentifierArgument.id())
                                .executes(QuestProbeCommands::visible)));
    }

    static LiteralArgumentBuilder<CommandSourceStack> leaderboard() {
        return Commands.literal("leaderboard")
                .then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("quest", IdentifierArgument.id())
                                .executes(QuestProbeCommands::leaderboard)));
    }

    static LiteralArgumentBuilder<CommandSourceStack> inbox() {
        return Commands.literal("inbox")
                .then(Commands.argument("player", EntityArgument.player())
                        .executes(QuestProbeCommands::inbox));
    }

    static LiteralArgumentBuilder<CommandSourceStack> view() {
        return Commands.literal("view")
                .then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("quest", IdentifierArgument.id())
                                .executes(QuestProbeCommands::view)));
    }

    private static int book(CommandContext<CommandSourceStack> context) {
        QuestBook book = QuestBook.get();
        context.getSource().sendSuccess(() -> Component.literal("questlines=" + book.questlines().size()
                + " quests=" + book.quests().size() + " problems=" + book.problems().size()), false);
        return book.quests().size();
    }

    private static int text(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        Quest quest = quest(context);
        String objectiveId = StringArgument.getString(context, "objective");
        Objective objective = quest.objective(objectiveId);
        if (objective == null) {
            throw QuestlinesTestCommand.unknownQuest(quest.id() + "/" + objectiveId);
        }
        Component text = objective.displayText();
        JsonElement json = ComponentSerialization.CODEC
                .encodeStart(context.getSource().getServer().registryAccess().createSerializationContext(JsonOps.INSTANCE), text)
                .getOrThrow();
        context.getSource().sendSuccess(() -> Component.literal("text=" + text.getString()), false);
        context.getSource().sendSuccess(() -> Component.literal("json=" + json), false);
        return 1;
    }

    private static int state(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(context, "player");
        Quest quest = quest(context);
        QuestState state = QuestStates.state(QuestBook.get(), QuestEngine.data(player), quest);
        context.getSource().sendSuccess(() -> Component.literal(quest.id() + " state=" + state.name()), false);
        return state.ordinal();
    }

    private static int count(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(context, "player");
        Quest quest = quest(context);
        String objective = StringArgument.getString(context, "objective");
        int count = QuestEngine.data(player).get(quest.id()).count(objective);
        context.getSource().sendSuccess(() -> Component.literal(quest.id() + "/" + objective + " count=" + count), false);
        return count;
    }

    private static int visible(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(context, "player");
        Quest quest = quest(context);
        boolean visible = QuestStates.visibility(QuestBook.get(), QuestEngine.data(player)).getOrDefault(quest.id(), false);
        context.getSource().sendSuccess(() -> Component.literal(quest.id() + " visible=" + visible), false);
        return visible ? 1 : 0;
    }

    private static int leaderboard(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(context, "player");
        Quest quest = quest(context);
        var progress = QuestEngine.data(player).get(quest.id());
        StringBuilder rows = new StringBuilder();
        for (var row : progress.leaderboard()) {
            rows.append(' ').append(Teams.name(context.getSource().getServer(), row.player()))
                    .append('=').append(row.amount());
        }
        int rank = progress.rank(player.getUUID());
        context.getSource().sendSuccess(() -> Component.literal("rank=" + rank + " board=" + rows.toString().trim()), false);
        return rank;
    }

    private static int inbox(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(context, "player");
        int count = QuestEngine.data(player).inbox().size();
        context.getSource().sendSuccess(() -> Component.literal("inbox=" + count), false);
        return count;
    }

    private static int view(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(context, "player");
        Quest quest = quest(context);
        QuestBook book = QuestBook.get();
        var data = QuestEngine.data(player);
        var sent = BookViews.build(book, data, BookViews.shape(book, data));
        Identifier placeholder = BookViews.placeholderId(quest.id());
        var view = sent.quests().stream().filter(v -> v.id().equals(quest.id()) || v.id().equals(placeholder)).findFirst();
        String text = view.map(v -> "view=" + (v.id().equals(placeholder) ? "placeholder" : "shown")
                + " id=" + v.id() + " title=" + v.title().getString()
                + " objectives=" + String.join("|", v.objectives().stream().map(o -> o.text().getString()).toList())
                + " rewards=" + String.join("|", v.rewards().stream().map(r -> r.text().getString()).toList()))
                .orElse("view=absent");
        context.getSource().sendSuccess(() -> Component.literal(text), false);
        return view.isPresent() ? 1 : 0;
    }
}
