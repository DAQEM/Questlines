package com.daqem.questlines.test.command;

import com.daqem.knot.Knot;
import com.daqem.knot.api.platform.Platform;
import com.daqem.questlines.integration.placeholders.PlaceholdersCompat;
import com.daqem.questlines.test.TestMod;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.ConcurrentHashMap;

/**
 * What the mod loader and other mods see of Questlines: permission nodes ({@code permission}), Text Placeholder API
 * placeholders ({@code placeholder}) and item and fluid transfer into world blocks ({@code pipe_item},
 * {@code pipe_fluid}).
 */
final class PlatformTestCommands {

    private PlatformTestCommands() {
    }

    static LiteralArgumentBuilder<CommandSourceStack> permission() {
        return Commands.literal("permission")
                .then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("node", StringArgument.word())
                                .then(Commands.literal("allow").executes(c -> permission(c, Boolean.TRUE)))
                                .then(Commands.literal("deny").executes(c -> permission(c, Boolean.FALSE)))
                                .then(Commands.literal("clear").executes(c -> permission(c, null)))));
    }

    static LiteralArgumentBuilder<CommandSourceStack> placeholder() {
        return Commands.literal("placeholder")
                .then(Commands.argument("player", EntityArgument.player())
                        .then(Commands.argument("id", IdentifierArgument.id())
                                .executes(c -> placeholder(c, null))
                                .then(Commands.argument("argument", StringArgument.greedyString())
                                        .executes(c -> placeholder(c, StringArgument.getString(c, "argument"))))));
    }

    /** {@code <literal> <pos> <resource> <amount>}, where {@code resource} names an item or, with {@code fluid}, a fluid. */
    static LiteralArgumentBuilder<CommandSourceStack> pipe(String literal, String resource, boolean fluid) {
        return Commands.literal(literal)
                .then(Commands.argument("pos", BlockPosArgument.blockPos())
                        .then(Commands.argument(resource, IdentifierArgument.id())
                                .then(Commands.argument("amount", IntegerArgument.integer(1))
                                        .executes(c -> pipe(c, fluid)))));
    }

    /** Decides a permission node for a player through the Fabric test hook; returns 0 where no hook answers it. */
    private static int permission(CommandContext<CommandSourceStack> context, @Nullable Boolean allow)
            throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(context, "player");
        String node = StringArgument.getString(context, "node");
        var nodes = TestMod.PERMISSIONS.computeIfAbsent(player.getUUID(), id -> new ConcurrentHashMap<>());
        if (allow == null) {
            nodes.remove(node);
        } else {
            nodes.put(node, allow);
        }
        // Command trees are filtered per player; resend them so the client sees the change.
        context.getSource().getServer().getCommands().sendCommands(player);
        boolean hooked = Platform.INFO.isModLoaded("fabric-permissions-api-v0");
        context.getSource().sendSuccess(() -> Component.literal("permission " + node + "=" + allow + " hooked=" + hooked), false);
        return hooked ? 1 : 0;
    }

    /** Resolves a Text Placeholder API placeholder as the player sees it: {@code value=...} or {@code invalid=...}. */
    private static int placeholder(CommandContext<CommandSourceStack> context, @Nullable String argument)
            throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(context, "player");
        Identifier id = IdentifierArgument.getId(context, "id");
        if (!PlaceholdersCompat.isLoaded()) {
            context.getSource().sendFailure(Component.literal("placeholder mod missing"));
            return 0;
        }
        String result = PlaceholderProbe.resolve(player, id, argument);
        context.getSource().sendSuccess(() -> Component.literal(result), false);
        return result.startsWith("value=") ? 1 : 0;
    }

    /** Inserts into the block from above as a pipe would; prints and returns how much was taken. */
    private static int pipe(CommandContext<CommandSourceStack> context, boolean fluid) throws CommandSyntaxException {
        BlockPos pos = BlockPosArgument.getLoadedBlockPos(context, "pos");
        int amount = IntegerArgument.getInteger(context, "amount");
        ServerLevel level = context.getSource().getLevel();
        int inserted;
        if (fluid) {
            Fluid type = BuiltInRegistries.FLUID.getValue(IdentifierArgument.getId(context, "fluid"));
            inserted = Knot.FLUID_TRANSFER.insertFluid(level, pos, Direction.UP, type, amount, false);
        } else {
            Item item = BuiltInRegistries.ITEM.getValue(IdentifierArgument.getId(context, "item"));
            ItemStack rest = Knot.ITEM_TRANSFER.insertItem(level, pos, Direction.UP, new ItemStack(item, amount));
            inserted = amount - rest.getCount();
        }
        int result = inserted;
        context.getSource().sendSuccess(() -> Component.literal("inserted=" + result), false);
        return result;
    }
}
