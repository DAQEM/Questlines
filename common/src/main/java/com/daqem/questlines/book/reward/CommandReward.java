package com.daqem.questlines.book.reward;

import com.daqem.questlines.Questlines;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/**
 * Runs a command as the server, positioned at the player. {@code {player}} is replaced with the player's name
 * and {@code {uuid}} with their UUID.
 */
public class CommandReward extends Reward {

    public static final Identifier TYPE = Identifier.fromNamespaceAndPath(Questlines.MOD_ID, "command");

    private final String command;

    public CommandReward(@Nullable Component title, @Nullable ItemStackTemplate icon, String command) {
        super(title, icon);
        this.command = command.startsWith("/") ? command.substring(1) : command;
    }

    @Override
    public Identifier type() {
        return TYPE;
    }

    @Override
    public void grant(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        if (server == null) {
            return;
        }
        String resolved = command
                .replace("{player}", player.getName().getString())
                .replace("{uuid}", player.getStringUUID());
        CommandSourceStack source = server.createCommandSourceStack(player.level())
                .withEntity(player)
                .withPosition(player.position())
                .withSuppressedOutput();
        server.getCommands().performPrefixedCommand(source, resolved);
    }

    @Override
    protected Component describe() {
        return Questlines.API.translatable("reward.command");
    }

    @Override
    protected @Nullable ItemStackTemplate defaultIcon() {
        return new ItemStackTemplate(Items.COMMAND_BLOCK);
    }
}
