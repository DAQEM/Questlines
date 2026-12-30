package com.daqem.questlines.test.command;

import com.daqem.questlines.admin.AdminViews;
import com.daqem.questlines.network.ServerboundAdminPacket;
import com.daqem.questlines.progress.ProgressStorage;
import com.daqem.questlines.test.TestMod;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * Server-side state around the quests: the test mod's API event counters ({@code events}), world progress storage
 * ({@code storage}) and the admin view ({@code admin}).
 */
final class ServerHookCommands {

    private ServerHookCommands() {
    }

    static LiteralArgumentBuilder<CommandSourceStack> events() {
        return Commands.literal("events")
                .executes(ServerHookCommands::events)
                .then(Commands.literal("reset")
                        .executes(ServerHookCommands::resetEvents))
                .then(Commands.literal("cancel_next_claim")
                        .executes(ServerHookCommands::cancelNextClaim));
    }

    static LiteralArgumentBuilder<CommandSourceStack> storage() {
        return Commands.literal("storage")
                .then(Commands.literal("has").then(Commands.argument("name", StringArgument.word())
                        .executes(c -> storage(c, false))))
                .then(Commands.literal("drop").then(Commands.argument("name", StringArgument.word())
                        .executes(c -> storage(c, true))))
                .then(Commands.literal("last_save").then(Commands.argument("player", EntityArgument.player())
                        .executes(ServerHookCommands::lastSave)));
    }

    static LiteralArgumentBuilder<CommandSourceStack> admin() {
        return Commands.literal("admin")
                .then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("action", StringArgument.word())
                                .executes(c -> admin(c, null))
                                .then(Commands.argument("quest", IdentifierArgument.id())
                                        .executes(c -> admin(c, IdentifierArgument.getId(c, "quest"))))));
    }

    private static int events(CommandContext<CommandSourceStack> context) {
        String summary = "unlocked=" + TestMod.UNLOCKED_COUNT.get()
                + " progressed=" + TestMod.PROGRESSED_COUNT.get()
                + " completed=" + TestMod.COMPLETED_COUNT.get()
                + " claimed=" + TestMod.CLAIMED_COUNT.get()
                + " reset=" + TestMod.RESET_COUNT.get()
                + " reloaded=" + TestMod.RELOADED_COUNT.get()
                + " custom_reward=" + TestMod.CUSTOM_REWARD_COUNT.get();
        context.getSource().sendSuccess(() -> Component.literal(summary), false);
        return TestMod.RELOADED_COUNT.get();
    }

    private static int resetEvents(CommandContext<CommandSourceStack> context) {
        TestMod.resetEventCounters();
        context.getSource().sendSuccess(() -> Component.literal("events reset"), false);
        return 1;
    }

    private static int cancelNextClaim(CommandContext<CommandSourceStack> context) {
        TestMod.CANCEL_NEXT_CLAIM.set(true);
        context.getSource().sendSuccess(() -> Component.literal("will cancel next claim"), false);
        return 1;
    }

    private static int storage(CommandContext<CommandSourceStack> context, boolean drop) {
        String name = StringArgument.getString(context, "name");
        UUID uuid = TestMod.KNOWN_PLAYERS.get(name);
        var server = context.getSource().getServer();
        boolean present = uuid != null && ProgressStorage.find(server, uuid).isPresent();
        if (drop && present) {
            ProgressStorage.remove(server, uuid);
        }
        context.getSource().sendSuccess(() -> Component.literal("stored=" + present + " dropped=" + (drop && present)), false);
        return present ? 1 : 0;
    }

    private static int lastSave(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(context, "player");
        Boolean changed = ProgressStorage.lastSaveChanged(player.getUUID());
        context.getSource().sendSuccess(() -> Component.literal("last_save_changed=" + changed), false);
        return changed == null ? -1 : changed ? 1 : 0;
    }

    /**
     * Runs an admin screen button for {@code player} as if clicked: the same packet handling, permission checks
     * included. Prints {@code viewing=<target>} and returns 1 while the player has an admin view open.
     */
    private static int admin(CommandContext<CommandSourceStack> context, @Nullable Identifier quest)
            throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(context, "player");
        String target = AdminViews.viewing(player);
        String action = StringArgument.getString(context, "action").toUpperCase(Locale.ROOT);
        if (target != null && !action.equals("STATUS")) {
            AdminViews.handle(player, new ServerboundAdminPacket(target, ServerboundAdminPacket.Action.valueOf(action),
                    Optional.ofNullable(quest)));
        }
        String now = AdminViews.viewing(player);
        context.getSource().sendSuccess(() -> Component.literal("viewing=" + now), false);
        return now == null ? 0 : 1;
    }
}
