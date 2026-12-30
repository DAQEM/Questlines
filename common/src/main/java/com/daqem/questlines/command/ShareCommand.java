package com.daqem.questlines.command;

import com.daqem.questlines.api.QuestlinesPermissions;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.Waypoint;
import com.daqem.questlines.engine.QuestEngine;
import com.daqem.questlines.engine.QuestStates;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static com.daqem.questlines.command.QuestlinesCommand.text;

/**
 * {@code /questlines share <quest>}: posts a quest to chat as a link that opens it in everyone's quest book, with its
 * waypoint when it has one.
 */
public final class ShareCommand {

    /** Milliseconds between two shares by the same player, so the button cannot spam chat. */
    private static final long SHARE_COOLDOWN_MILLIS = 3000L;
    private static final Map<UUID, Long> LAST_SHARE = new ConcurrentHashMap<>();

    private ShareCommand() {
    }

    /** Drops the share cooldown of a player who left. */
    public static void forget(UUID player) {
        LAST_SHARE.remove(player);
    }

    /** Drops every share cooldown, when the server stops. */
    public static void clear() {
        LAST_SHARE.clear();
    }

    static LiteralArgumentBuilder<CommandSourceStack> build() {
        return Commands.literal("share")
                .requires(QuestlinesPermissions.SHARE.require())
                .then(Commands.argument("quest", IdentifierArgument.id())
                        .executes(ShareCommand::share));
    }

    /** Only quests the sharing player can see may be shared, so secret quests stay secret. */
    private static int share(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        Identifier id = IdentifierArgument.getId(context, "quest");
        QuestBook book = QuestBook.get();
        Quest quest = book.quest(id);
        if (quest == null || !QuestStates.visibility(book, QuestEngine.data(player)).getOrDefault(quest.id(), false)) {
            throw QuestlinesCommand.unknownQuest(id);
        }
        long now = System.currentTimeMillis();
        Long last = LAST_SHARE.get(player.getUUID());
        if (last != null && now - last < SHARE_COOLDOWN_MILLIS) {
            context.getSource().sendFailure(text("share_cooldown", "Wait a moment before sharing another quest"));
            return 0;
        }
        LAST_SHARE.put(player.getUUID(), now);
        context.getSource().getServer().getPlayerList().broadcastSystemMessage(shareMessage(player.getDisplayName(), quest), false);
        return 1;
    }

    static Component shareMessage(Component sharer, Quest quest) {
        MutableComponent message = text("shared", "%s shared a quest: %s", sharer, questLink(quest)).copy();
        List<Waypoint> waypoints = quest.waypoints();
        if (!waypoints.isEmpty()) {
            message.append(" ").append(text("shared_location", "at %s", coordinatesLink(waypoints.getFirst())));
        }
        return message;
    }

    /** The quest title in brackets; hovering shows title and subtitle, clicking opens the quest. */
    private static Component questLink(Quest quest) {
        MutableComponent hover = quest.title().copy().withStyle(ChatFormatting.GOLD);
        if (!quest.subtitle().getString().isEmpty()) {
            hover.append("\n").append(quest.subtitle().copy().withStyle(ChatFormatting.GRAY));
        }
        hover.append("\n").append(text("share_open", "Click to open in your quest book").copy().withStyle(ChatFormatting.DARK_GRAY));
        return ComponentUtils.wrapInSquareBrackets(quest.title()).withStyle(style -> style
                .withColor(ChatFormatting.GOLD)
                .withClickEvent(new ClickEvent.RunCommand("/questlines open " + quest.id()))
                .withHoverEvent(new HoverEvent.ShowText(hover)));
    }

    /** The waypoint's coordinates in brackets; clicking copies them. */
    private static Component coordinatesLink(Waypoint waypoint) {
        return ComponentUtils.wrapInSquareBrackets(Component.literal(waypoint.coordinates()))
                .withStyle(style -> style
                        .withColor(ChatFormatting.AQUA)
                        .withClickEvent(new ClickEvent.CopyToClipboard(waypoint.coordinates()))
                        .withHoverEvent(new HoverEvent.ShowText(
                                text("share_copy", "Click to copy the coordinates"))));
    }
}
