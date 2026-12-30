package com.daqem.questlines.command;

import com.daqem.questlines.admin.AdminViews;
import com.daqem.questlines.api.QuestlinesPermissions;
import com.daqem.questlines.progress.SharedProgress;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

import static com.daqem.questlines.command.QuestlinesCommand.QUESTS;
import static com.daqem.questlines.command.QuestlinesCommand.oneProfile;
import static com.daqem.questlines.command.QuestlinesCommand.requireQuest;
import static com.daqem.questlines.command.QuestlinesCommand.text;

/**
 * {@code /questlines admin <player>|team <key> [quest]}: opens the quest book of another player or of a team's shared
 * progress in the admin view, optionally on one quest.
 */
final class AdminCommand {

    private AdminCommand() {
    }

    static LiteralArgumentBuilder<CommandSourceStack> build() {
        return Commands.literal("admin")
                .requires(QuestlinesPermissions.ADMIN_VIEW.require())
                .then(Commands.literal("team")
                        .then(Commands.argument("key", StringArgument.string())
                                .suggests(SuggestionProviders.serverOnly((server, c, builder) -> SuggestionContext.suggest(
                                        SharedProgress.keys(server).stream().map(k -> "\"" + k + "\""), builder)))
                                .executes(c -> adminTeam(c, null))
                                .then(Commands.argument("quest", IdentifierArgument.id())
                                        .suggests(QUESTS)
                                        .executes(c -> adminTeam(c, requireQuest(c, "quest").id())))))
                .then(Commands.argument("player", GameProfileArgument.gameProfile())
                        .executes(c -> adminPlayer(c, null))
                        .then(Commands.argument("quest", IdentifierArgument.id())
                                .suggests(QUESTS)
                                .executes(c -> adminPlayer(c, requireQuest(c, "quest").id()))));
    }

    private static int adminPlayer(CommandContext<CommandSourceStack> context, @Nullable Identifier focus) throws CommandSyntaxException {
        ServerPlayer admin = context.getSource().getPlayerOrException();
        // A UUID opens that player's record directly, even when the name cache does not know them.
        UUID typed = typedUuid(context, "player");
        if (typed != null) {
            MinecraftServer server = context.getSource().getServer();
            String name = server.services().nameToIdCache().get(typed).map(NameAndId::name).orElse(typed.toString());
            return adminOpen(context, admin, AdminViews.playerTarget(typed), name, focus);
        }
        NameAndId profile = oneProfile(context, "player");
        if (profile == null) {
            return 0;
        }
        return adminOpen(context, admin, AdminViews.playerTarget(profile.id()), profile.name(), focus);
    }

    /** The text typed for argument {@code name} when it is a UUID, else null. */
    private static @Nullable UUID typedUuid(CommandContext<CommandSourceStack> context, String name) {
        for (var node : context.getNodes()) {
            if (node.getNode().getName().equals(name)) {
                return parseUuid(node.getRange().get(context.getInput()));
            }
        }
        return null;
    }

    private static @Nullable UUID parseUuid(String text) {
        if (text.length() != 36 || text.chars().filter(c -> c == '-').count() != 4) {
            return null;
        }
        try {
            return UUID.fromString(text);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static int adminTeam(CommandContext<CommandSourceStack> context, @Nullable Identifier focus) throws CommandSyntaxException {
        ServerPlayer admin = context.getSource().getPlayerOrException();
        String key = StringArgument.getString(context, "key");
        return adminOpen(context, admin, AdminViews.teamTarget(key), key, focus);
    }

    private static int adminOpen(CommandContext<CommandSourceStack> context, ServerPlayer admin, String target, String label,
                                 @Nullable Identifier focus) {
        if (!AdminViews.open(admin, target, focus)) {
            context.getSource().sendFailure(text("admin_no_progress", "%s has no quest progress", label));
            return 0;
        }
        context.getSource().sendSuccess(() -> text("admin_opened", "Viewing the quest book of %s", label), false);
        return 1;
    }
}
