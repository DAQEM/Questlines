package com.daqem.questlines.command;

import com.daqem.knot.Knot;
import com.daqem.questlines.Questlines;
import com.daqem.questlines.api.QuestlinesPermissions;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.files.LiveBook;
import com.daqem.questlines.config.QuestlinesServerConfig;
import com.daqem.questlines.editor.EditorServer;
import com.daqem.questlines.network.ClientboundOpenBookPacket;
import com.daqem.questlines.network.ClientboundOpenHudEditorPacket;
import com.daqem.questlines.network.ServerboundEditorPacket;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.Optional;

/**
 * The {@code /questlines} command. Each subtree is built by its own class ({@link ProgressCommand},
 * {@link PartyCommand}, {@link DebugCommand}, ...); this class assembles them in order and holds the small screen
 * openers, plus what the subtrees share: chat texts, the quest argument and its suggestions.
 */
public final class QuestlinesCommand {

    private static final DynamicCommandExceptionType UNKNOWN_QUEST =
            new DynamicCommandExceptionType(id -> text("unknown_quest", "Unknown quest: %s", String.valueOf(id)));

    // 26.4 only accepts suggestion providers that wrap a CustomSuggestion (validated by Fabric's command API).
    static final SuggestionProvider<CommandSourceStack> QUESTS = SuggestionProviders.serverOnly((server, context, builder) ->
            SuggestionContext.suggestResource(QuestBook.get().quests().stream().map(Quest::id), builder));

    private QuestlinesCommand() {
    }

    /** Dedicated servers have no mod translations, so the console gets the English fallback. */
    static Component text(String key, String fallback, Object... args) {
        return Component.translatableWithFallback(Questlines.MOD_ID + ".command." + key, fallback, args);
    }

    /** The quest named by argument {@code arg}; fails the command when the book has no such quest. */
    static Quest requireQuest(CommandContext<CommandSourceStack> context, String arg) throws CommandSyntaxException {
        return requireQuest(IdentifierArgument.getId(context, arg));
    }

    static Quest requireQuest(Identifier id) throws CommandSyntaxException {
        Quest quest = QuestBook.get().quest(id);
        if (quest == null) {
            throw unknownQuest(id);
        }
        return quest;
    }

    static CommandSyntaxException unknownQuest(Identifier id) {
        return UNKNOWN_QUEST.create(id);
    }

    /**
     * The one player named by game profile argument {@code arg}. When it names none or several, tells the source to
     * choose exactly one and returns null.
     */
    static @Nullable NameAndId oneProfile(CommandContext<CommandSourceStack> context, String arg) throws CommandSyntaxException {
        Collection<NameAndId> profiles = GameProfileArgument.getGameProfiles(context, arg);
        if (profiles.size() != 1) {
            context.getSource().sendFailure(text("admin_one_player", "Choose exactly one player"));
            return null;
        }
        return profiles.iterator().next();
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        QuestlinesPermissions.declareAll();
        dispatcher.register(Commands.literal(Questlines.MOD_ID)
                .then(edit())
                .then(BlockCommand.build())
                .then(reload())
                .then(BackupCommand.build())
                .then(ImportExportCommand.importBook())
                .then(ImportExportCommand.export())
                .then(open())
                .then(ShareCommand.build())
                .then(hud())
                .then(ValidateCommand.problems())
                .then(ValidateCommand.validate())
                .then(RewardsCommand.build())
                .then(DebugCommand.build())
                .then(PartyCommand.build())
                .then(StageCommand.build())
                .then(LockCommand.build())
                .then(AdminCommand.build())
                .then(ProgressCommand.build())
                .then(PackmakerCommand.playtest())
                .then(PackmakerCommand.stats()));
    }

    /** Opening the editor is allowed to everyone; the editor checks its own node and answers with a denial. */
    private static LiteralArgumentBuilder<CommandSourceStack> edit() {
        return Commands.literal("edit").requires(QuestlinesPermissions.OPEN.require()).executes(c -> {
            ServerPlayer player = c.getSource().getPlayerOrException();
            if (!QuestlinesServerConfig.EDITOR_ENABLED.get()) {
                c.getSource().sendFailure(text("edit.disabled", "The quest editor is turned off in this server's Questlines config (editor.enabled)"));
                return 0;
            }
            EditorServer.handle(player, new ServerboundEditorPacket("", new ServerboundEditorPacket.Open()));
            return QuestlinesPermissions.canEdit(player) ? 1 : 0;
        });
    }

    private static LiteralArgumentBuilder<CommandSourceStack> reload() {
        return Commands.literal("reload").requires(QuestlinesPermissions.RELOAD.require())
                .executes(c -> LiveBook.reload(c.getSource().getServer()));
    }

    /** {@code /questlines open [quest]}: opens the quest book, optionally on one quest. */
    private static LiteralArgumentBuilder<CommandSourceStack> open() {
        return Commands.literal("open")
                .requires(QuestlinesPermissions.OPEN.require())
                .executes(context -> open(context, Optional.empty()))
                .then(Commands.argument("quest", IdentifierArgument.id())
                        .suggests(QUESTS)
                        .executes(context -> open(context, Optional.of(requireQuest(context, "quest").id()))));
    }

    private static int open(CommandContext<CommandSourceStack> context, Optional<Identifier> quest) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        Knot.NETWORKING.sendToPlayer(player, new ClientboundOpenBookPacket(quest));
        return 1;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> hud() {
        return Commands.literal("hud")
                .requires(QuestlinesPermissions.OPEN.require())
                .executes(context -> {
                    ServerPlayer player = context.getSource().getPlayerOrException();
                    Knot.NETWORKING.sendToPlayer(player, ClientboundOpenHudEditorPacket.INSTANCE);
                    return 1;
                });
    }
}
