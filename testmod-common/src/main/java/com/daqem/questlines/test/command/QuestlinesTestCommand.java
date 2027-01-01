package com.daqem.questlines.test.command;

import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.test.TestMod;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * Test-only command that exposes quest engine internals so in-game tests can drive and observe quests without the
 * quest book screen:
 * <ul>
 *     <li>{@code /questlines_test book}: prints questline, quest and problem counts, returns the quest count</li>
 *     <li>{@code /questlines_test text <quest> <objective>}: prints the objective's display text as the server
 *     resolves it ({@code text=...}) and as serialized JSON ({@code json=...})</li>
 *     <li>{@code /questlines_test state <player> <quest>}: prints the quest state, returns its ordinal</li>
 *     <li>{@code /questlines_test count <player> <quest> <objective>}: returns the objective progress</li>
 *     <li>{@code /questlines_test visible <player> <quest>}: returns 1 if the quest is visible to the player</li>
 *     <li>{@code /questlines_test submit <player> <quest> <objective>}: presses the submit/check button</li>
 *     <li>{@code /questlines_test claim <player> <quest>}: presses the claim button</li>
 *     <li>{@code /questlines_test draft <player> <quest>}: returns 1 if the player's editor draft has the document</li>
 *     <li>{@code /questlines_test editor <player> <action> [payload]}: sends an editor request as the player's client;
 *     {@code set <quest> <key> <json>} changes one property. {@code editor state} prints editors, locks and conflicts;
 *     {@code editor check_files} checks the book folder for outside changes now</li>
 *     <li>{@code /questlines_test view <player> <quest>}: prints the quest as the book sent to the player shows it
 *     ({@code view=shown|placeholder|absent}, title, objective and reward texts); returns 1 unless absent</li>
 *     <li>{@code /questlines_test storage has|drop <name>}: whether a (possibly offline) player has a world progress
 *     record, or deletes it so the player file copy is migrated again</li>
 *     <li>{@code /questlines_test storage last_save <player>}: 1 if the player's last save found changed progress
 *     (and marked the world file dirty), 0 if not, -1 before the first save</li>
 *     <li>{@code /questlines_test pipe_item <pos> <item> <count>} and {@code pipe_fluid <pos> <fluid> <mb>}: insert
 *     into the block from above through the loader's item or fluid transfer API, as a pipe would; print and return
 *     how much was taken</li>
 * </ul>
 *
 * <p>The subcommands are built by {@link QuestProbeCommands}, {@link QuestActionCommands}, {@link EditorTestCommands},
 * {@link ServerHookCommands} and {@link PlatformTestCommands}; this class assembles them in order.</p>
 */
public final class QuestlinesTestCommand {

    private static final DynamicCommandExceptionType UNKNOWN_QUEST =
            new DynamicCommandExceptionType(id -> Component.literal("Unknown quest: " + id));

    private QuestlinesTestCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal(TestMod.MOD_ID)
                .requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
                .then(QuestProbeCommands.book())
                .then(QuestProbeCommands.text())
                .then(QuestProbeCommands.state())
                .then(QuestProbeCommands.count())
                .then(QuestProbeCommands.visible())
                .then(QuestActionCommands.submit())
                .then(QuestActionCommands.accept())
                .then(QuestActionCommands.claim())
                .then(QuestActionCommands.crate())
                .then(ServerHookCommands.events())
                .then(QuestProbeCommands.leaderboard())
                .then(QuestActionCommands.apiAdd())
                .then(ServerHookCommands.storage())
                .then(EditorTestCommands.draft())
                .then(EditorTestCommands.editor())
                .then(QuestProbeCommands.inbox())
                .then(QuestProbeCommands.view())
                .then(QuestActionCommands.claimInbox())
                .then(PlatformTestCommands.permission())
                .then(ServerHookCommands.admin())
                .then(PlatformTestCommands.placeholder())
                .then(PlatformTestCommands.pipe("pipe_item", "item", false))
                .then(PlatformTestCommands.pipe("pipe_fluid", "fluid", true)));
    }

    /** The quest of argument {@code quest}; fails the command when the book has no such quest. */
    static Quest quest(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        Identifier id = IdentifierArgument.getId(context, "quest");
        Quest quest = QuestBook.get().quest(id);
        if (quest == null) {
            throw unknownQuest(id);
        }
        return quest;
    }

    static CommandSyntaxException unknownQuest(Object id) {
        return UNKNOWN_QUEST.create(id);
    }
}
