package com.daqem.questlines.command;

import com.daqem.questlines.api.QuestlinesPermissions;
import com.daqem.questlines.config.QuestlinesServerConfig;
import com.daqem.questlines.editor.PackmakerServer;
import com.daqem.questlines.engine.Playtest;
import com.daqem.questlines.engine.QuestStatistics;
import com.daqem.questlines.progress.QuestStats;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

import java.util.Locale;

import static com.daqem.questlines.command.QuestlinesCommand.QUESTS;
import static com.daqem.questlines.command.QuestlinesCommand.text;

/**
 * {@code /questlines playtest start [fresh]|stop|status} and {@code /questlines stats [quest]}: the pack maker's
 * tools for trying out and measuring a book.
 */
final class PackmakerCommand {

    private static final SimpleCommandExceptionType PLAYTEST_DENIED = new SimpleCommandExceptionType(
            text("playtest.denied", "You need the questlines.command.playtest permission to playtest"));
    private static final SimpleCommandExceptionType PLAYTEST_DISABLED = new SimpleCommandExceptionType(
            text("playtest.disabled", "Playtest is turned off in this server's Questlines config (editor.enabled)"));

    private PackmakerCommand() {
    }

    /** Commands only accept permission checks here; editors without the node still use the Playtest button in the book. */
    static LiteralArgumentBuilder<CommandSourceStack> playtest() {
        return Commands.literal("playtest").requires(QuestlinesPermissions.PLAYTEST.require())
                .then(Commands.literal("start").executes(c -> start(c, false))
                        .then(Commands.literal("fresh").executes(c -> start(c, true))))
                .then(Commands.literal("stop").executes(PackmakerCommand::stop))
                .then(Commands.literal("status").executes(PackmakerCommand::status));
    }

    static LiteralArgumentBuilder<CommandSourceStack> stats() {
        return Commands.literal("stats").requires(QuestlinesPermissions.STATS.require())
                .executes(PackmakerCommand::summary)
                .then(Commands.argument("quest", IdentifierArgument.id()).suggests(QUESTS)
                        .executes(PackmakerCommand::quest));
    }

    /** The player running the command; fails it when they may not playtest. */
    private static ServerPlayer editor(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        if (!QuestlinesServerConfig.EDITOR_ENABLED.get()) {
            throw PLAYTEST_DISABLED.create();
        }
        if (!PackmakerServer.mayPlaytest(player)) {
            throw PLAYTEST_DENIED.create();
        }
        return player;
    }

    private static int start(CommandContext<CommandSourceStack> context, boolean fresh) throws CommandSyntaxException {
        ServerPlayer player = editor(context);
        if (!Playtest.start(player, fresh)) {
            context.getSource().sendFailure(text("playtest.already", "You are already playtesting"));
            return 0;
        }
        context.getSource().sendSuccess(() -> text(fresh ? "playtest.started_fresh" : "playtest.started",
                fresh ? "Playtest started on empty progress. Your real progress is untouched."
                        : "Playtest started on a copy of your progress. Your real progress is untouched."), false);
        return 1;
    }

    private static int stop(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        if (!Playtest.stop(player)) {
            context.getSource().sendFailure(text("playtest.not_active", "You are not playtesting"));
            return 0;
        }
        context.getSource().sendSuccess(() -> text("playtest.stopped", "Playtest ended; your real progress is back"), false);
        return 1;
    }

    private static int status(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        boolean active = Playtest.active(player);
        context.getSource().sendSuccess(() -> text(active ? "playtest.active" : "playtest.inactive",
                active ? "Playtest is on" : "Playtest is off"), false);
        return active ? 1 : 0;
    }

    private static int summary(CommandContext<CommandSourceStack> context) {
        var stats = QuestStatistics.stats(context.getSource().getServer()).quests();
        int completed = stats.values().stream().mapToInt(QuestStats.Entry::completed).sum();
        boolean enabled = QuestStatistics.enabled();
        context.getSource().sendSuccess(() -> text("stats.summary", "Stats for %s quest(s), %s completion(s) (collection %s)",
                stats.size(), completed, enabled ? "on" : "off"), false);
        return stats.size();
    }

    private static int quest(CommandContext<CommandSourceStack> context) {
        Identifier id = IdentifierArgument.getId(context, "quest");
        QuestStats.Entry entry = QuestStatistics.stats(context.getSource().getServer()).get(id);
        if (entry == null) {
            context.getSource().sendSuccess(() -> text("stats.none", "No stats for %s", id.toString()), false);
            return 0;
        }
        double median = entry.median();
        String time = median < 0 ? "-" : String.format(Locale.ROOT, "%.1fs", median / 20.0);
        context.getSource().sendSuccess(() -> Component.literal(String.format(Locale.ROOT,
                "%s: unlocked=%d completed=%d completions=%d rate=%.0f%% median=%s samples=%d", id, entry.unlocked(), entry.completed(),
                entry.completions(), entry.completionRate() * 100, time, entry.durations().size())), false);
        return entry.completed();
    }
}
