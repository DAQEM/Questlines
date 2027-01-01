package com.daqem.questlines.command;

import com.daqem.questlines.Questlines;
import com.daqem.questlines.api.QuestlinesPermissions;
import com.daqem.questlines.block.QuestBlockEntity;
import com.daqem.questlines.block.WorldBlockSettings;
import com.daqem.questlines.block.WorldBlockType;
import com.daqem.questlines.block.WorldBlocks;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.Arrays;
import java.util.Map;

/**
 * {@code /questlines block <pos> info|set <setting> <value>|clear <setting>|owner <player>}: reads and changes world
 * block settings without the configuration screen, for scripts, datapacks and tests. {@code owner} hands a block to
 * another player, for example one placed with {@code /setblock}, which has no owner.
 */
final class BlockCommand {

    private static final SimpleCommandExceptionType NOT_A_BLOCK = new SimpleCommandExceptionType(
            WorldBlocks.text("command.not_a_block", "There is no Questlines world block there"));

    /** Every setting name; suggestions run without the command source, so they cannot look at the block. */
    private static final SuggestionProvider<CommandSourceStack> SETTINGS = SuggestionProviders.serverOnly((server, context, builder) ->
            SuggestionContext.suggest(Arrays.stream(WorldBlockType.values())
                    .flatMap(type -> type.settings().stream()).map(WorldBlockSettings.Setting::key).distinct(), builder));

    private BlockCommand() {
    }

    static LiteralArgumentBuilder<CommandSourceStack> build() {
        return Commands.literal("block")
                .requires(QuestlinesPermissions.BLOCK.require())
                .then(Commands.argument("pos", BlockPosArgument.blockPos())
                        .then(Commands.literal("info").executes(BlockCommand::info))
                        .then(Commands.literal("set").then(Commands.argument("setting", StringArgument.word()).suggests(SETTINGS)
                                .then(Commands.argument("value", StringArgument.greedyString())
                                        .executes(c -> set(c, StringArgument.getString(c, "value"))))))
                        .then(Commands.literal("clear").then(Commands.argument("setting", StringArgument.word()).suggests(SETTINGS)
                                .executes(c -> set(c, ""))))
                        .then(Commands.literal("owner").then(Commands.argument("player", EntityArgument.player())
                                .executes(BlockCommand::owner))));
    }

    private static QuestBlockEntity block(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        BlockPos pos = BlockPosArgument.getLoadedBlockPos(context, "pos");
        if (context.getSource().getLevel().getBlockEntity(pos) instanceof QuestBlockEntity block) {
            return block;
        }
        throw NOT_A_BLOCK.create();
    }

    private static int info(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        QuestBlockEntity block = block(context);
        StringBuilder text = new StringBuilder(block.worldBlockType().id());
        text.append(" enabled=").append(block.worldBlockType().enabled());
        text.append(" owner=").append(block.ownerName().isEmpty() ? "-" : block.ownerName());
        for (WorldBlockSettings.Setting setting : block.worldBlockType().settings()) {
            String value = block.setting(setting.key());
            text.append(' ').append(setting.key()).append('=').append(value.isEmpty() ? "-" : value);
        }
        String message = text.toString();
        context.getSource().sendSuccess(() -> Component.literal(message), false);
        return block.worldBlockType().ordinal() + 1;
    }

    private static int owner(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        QuestBlockEntity block = block(context);
        ServerPlayer player = EntityArgument.getPlayer(context, "player");
        block.setOwner(player);
        context.getSource().sendSuccess(() -> WorldBlocks.text("command.set", "Set %s to %s", "owner", player.getName().getString()), true);
        return 1;
    }

    private static int set(CommandContext<CommandSourceStack> context, String value) throws CommandSyntaxException {
        QuestBlockEntity block = block(context);
        String key = StringArgument.getString(context, "setting");
        Component problem = block.apply(Map.of(key, value));
        if (problem != null) {
            context.getSource().sendFailure(problem);
            return 0;
        }
        context.getSource().sendSuccess(() -> WorldBlocks.text("command.set", "Set %s to %s", key, value.isEmpty() ? "-" : value), true);
        return 1;
    }
}
