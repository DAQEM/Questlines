package com.daqem.questlines.command;

import com.daqem.questlines.api.QuestlinesPermissions;
import com.daqem.questlines.engine.QuestEngine;
import com.daqem.questlines.engine.TeamTransitions;
import com.daqem.questlines.team.Parties;
import com.daqem.questlines.team.PartyScreens;
import com.daqem.questlines.team.Teams;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;

import java.util.List;

import static com.daqem.questlines.command.QuestlinesCommand.oneProfile;
import static com.daqem.questlines.command.QuestlinesCommand.text;

/**
 * {@code /questlines party [create|invite|join|leave|list|remove]}: Questlines' own parties for team quests. Without
 * a subcommand it opens the party screen; {@code join} and {@code leave} can preview what they change first.
 */
final class PartyCommand {

    private PartyCommand() {
    }

    static LiteralArgumentBuilder<CommandSourceStack> build() {
        return Commands.literal("party")
                .executes(PartyCommand::screen)
                .then(Commands.literal("create").requires(QuestlinesPermissions.PARTY_CREATE.require())
                        .executes(c -> party(c.getSource(), Parties.create(c.getSource().getPlayerOrException()), "party_created", "Created a party")))
                .then(Commands.literal("invite").requires(QuestlinesPermissions.PARTY_INVITE.require())
                        .then(Commands.argument("player", EntityArgument.player()).executes(PartyCommand::invite)))
                .then(Commands.literal("join").requires(QuestlinesPermissions.PARTY_JOIN.require())
                        .then(Commands.argument("player", EntityArgument.player()).executes(c -> party(c.getSource(),
                                        Parties.join(c.getSource().getPlayerOrException(), EntityArgument.getPlayer(c, "player")), "party_joined", "Joined the party"))
                                .then(Commands.literal("preview").executes(PartyCommand::joinPreview))))
                .then(Commands.literal("leave").requires(QuestlinesPermissions.PARTY_LEAVE.require())
                        .executes(c -> party(c.getSource(), Parties.leave(c.getSource().getPlayerOrException()), "party_left", "Left the party"))
                        .then(Commands.literal("preview").executes(c -> preview(c.getSource(),
                                TeamTransitions.previewLeave(c.getSource().getPlayerOrException())))))
                .then(Commands.literal("list").requires(QuestlinesPermissions.PARTY_LIST.require()).executes(PartyCommand::list))
                .then(Commands.literal("remove").requires(QuestlinesPermissions.PARTY_ADMIN.require())
                        .then(Commands.argument("player", GameProfileArgument.gameProfile()).executes(PartyCommand::remove)));
    }

    /**
     * {@code /questlines party}: opens the party screen, which needs {@link QuestlinesPermissions#PARTY_LIST} like its
     * packets do. Checked here rather than with {@code requires}, which would also hide the subcommands below.
     */
    private static int screen(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        if (!QuestlinesPermissions.PARTY_LIST.check(player)) {
            context.getSource().sendFailure(text("party_no_permission", "You may not do that"));
            return 0;
        }
        PartyScreens.send(player, true, null);
        return 1;
    }

    private static int party(CommandSourceStack source, Parties.Result result, String key, String fallback) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        if (result != Parties.Result.OK) {
            source.sendFailure(error(result));
            return 0;
        }
        source.sendSuccess(() -> text(key, fallback), false);
        // Team quests now use a different holder.
        QuestEngine.refresh(player);
        return 1;
    }

    private static Component error(Parties.Result result) {
        return switch (result) {
            case ALREADY_IN_PARTY -> text("party_already", "Already in a party; leave it first");
            case NOT_IN_PARTY -> text("party_none", "You are not in a party");
            case NOT_INVITED -> text("party_not_invited", "You have no invite to that party");
            case SELF -> text("party_self", "You cannot invite yourself");
            case OK -> Component.empty();
        };
    }

    private static int invite(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        ServerPlayer target = EntityArgument.getPlayer(context, "player");
        Parties.Result result = Parties.invite(player, target);
        if (result != Parties.Result.OK) {
            context.getSource().sendFailure(error(result));
            return 0;
        }
        String name = player.getName().getString();
        target.sendSystemMessage(text("party_invited", "%s invited you to their party. Join with /questlines party join %s", name, name));
        context.getSource().sendSuccess(() -> text("party_invite_sent", "Invited %s", target.getName().getString()), false);
        return 1;
    }

    /**
     * {@code /questlines party remove <player>}: an admin takes a player out of their party. Also works for offline
     * players: their team quests follow the leave policy at their next login.
     */
    private static int remove(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        NameAndId profile = oneProfile(context, "player");
        if (profile == null) {
            return 0;
        }
        Parties.Result result = Parties.remove(context.getSource().getServer(), profile.id());
        if (result != Parties.Result.OK) {
            context.getSource().sendFailure(text("party_target_none", "%s is not in a party", profile.name()));
            return 0;
        }
        ServerPlayer target = context.getSource().getServer().getPlayerList().getPlayer(profile.id());
        if (target != null) {
            QuestEngine.refresh(target);
        }
        context.getSource().sendSuccess(() -> text("party_removed", "Removed %s from their party", profile.name()), true);
        return 1;
    }

    private static int joinPreview(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        ServerPlayer inviter = EntityArgument.getPlayer(context, "player");
        var party = Parties.partyOf(context.getSource().getServer(), inviter.getUUID());
        if (party.isEmpty()) {
            context.getSource().sendFailure(error(Parties.Result.NOT_INVITED));
            return 0;
        }
        if (!Teams.partiesUsed()) {
            context.getSource().sendSuccess(() -> text("party_preview_unused", "Parties are not used for team quests on this server"), false);
            return 0;
        }
        return preview(context.getSource(), TeamTransitions.previewJoin(player, Parties.teamId(party.get())));
    }

    /** Lists what joining or leaving changes; returns the number of quests that change. */
    private static int preview(CommandSourceStack source, List<TeamTransitions.Change> changes) {
        if (changes.isEmpty()) {
            source.sendSuccess(() -> text("party_preview_none", "No quest progress changes"), false);
            return 0;
        }
        source.sendSuccess(() -> text("party_preview", "%s quest(s) change:", changes.size()), false);
        for (var change : changes) {
            source.sendSuccess(() -> text("party_preview_line", " %s: %s -> %s", change.quest(), change.before(), change.after()), false);
        }
        return changes.size();
    }

    private static int list(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        var server = context.getSource().getServer();
        var party = Parties.partyOf(server, player.getUUID());
        if (party.isEmpty()) {
            context.getSource().sendFailure(error(Parties.Result.NOT_IN_PARTY));
            return 0;
        }
        List<String> names = party.get().members().stream().map(id -> {
            ServerPlayer member = server.getPlayerList().getPlayer(id);
            return member != null ? member.getName().getString() : id.toString();
        }).toList();
        context.getSource().sendSuccess(() -> text("party_members", "Party (%s): %s", names.size(), String.join(", ", names)), false);
        return names.size();
    }
}
