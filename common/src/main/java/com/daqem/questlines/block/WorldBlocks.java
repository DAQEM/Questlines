package com.daqem.questlines.block;

import com.daqem.knot.Knot;
import com.daqem.questlines.Questlines;
import com.daqem.questlines.api.QuestlinesPermissions;
import com.daqem.questlines.network.ClientboundBlockScreenPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.Map;
import java.util.Optional;

/**
 * Server-side handling shared by the world blocks: who may configure them, opening the configuration screen and
 * applying its changes.
 */
public final class WorldBlocks {

    private WorldBlocks() {
    }

    /** Text with an English fallback, as messages may reach a dedicated server's console. */
    public static MutableComponent text(String key, String fallback, Object... args) {
        return Component.translatableWithFallback(Questlines.MOD_ID + ".block." + key, fallback, args);
    }

    /**
     * Players with editor permission configure every world block, also while the editor itself is turned off; a
     * Submission Station's owner configures their station.
     */
    public static boolean canConfigure(ServerPlayer player, QuestBlockEntity block) {
        return QuestlinesPermissions.hasEditorPermission(player)
                || (block.worldBlockType() == WorldBlockType.SUBMISSION_STATION && block.isOwner(player));
    }

    public static void disabledMessage(ServerPlayer player) {
        player.sendOverlayMessage(text("disabled", "This block is disabled on this server").withStyle(ChatFormatting.RED));
    }

    /** Opens the block's configuration screen for the player, when allowed (sneak-use with the Quest Book). */
    public static void openConfig(ServerPlayer player, BlockPos pos) {
        if (!(player.level().getBlockEntity(pos) instanceof QuestBlockEntity block)) {
            return;
        }
        if (!block.worldBlockType().enabled()) {
            disabledMessage(player);
            return;
        }
        if (!canConfigure(player, block)) {
            player.sendOverlayMessage(text("no_permission", "You may not configure this block").withStyle(ChatFormatting.RED));
            return;
        }
        Knot.NETWORKING.sendToPlayer(player, new ClientboundBlockScreenPacket(ClientboundBlockScreenPacket.Action.CONFIGURE, pos, Optional.empty()));
    }

    /** Applies changes from the configuration screen. */
    public static void configure(ServerPlayer player, BlockPos pos, Map<String, String> changes) {
        if (!player.isWithinBlockInteractionRange(pos, 4.0) || !player.level().isLoaded(pos)) {
            return;
        }
        BlockEntity entity = player.level().getBlockEntity(pos);
        if (!(entity instanceof QuestBlockEntity block) || !block.worldBlockType().enabled() || !canConfigure(player, block)) {
            return;
        }
        Component problem = block.apply(changes);
        if (problem != null) {
            player.sendSystemMessage(text("invalid", "Settings not saved: %s", problem).withStyle(ChatFormatting.RED));
        } else {
            player.sendOverlayMessage(text("saved", "Settings saved").withStyle(ChatFormatting.GREEN));
        }
    }
}
