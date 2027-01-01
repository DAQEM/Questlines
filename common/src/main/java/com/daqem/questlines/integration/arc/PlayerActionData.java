package com.daqem.questlines.integration.arc;

import com.daqem.arc.api.action.IActionType;
import com.daqem.arc.api.action.data.ActionDataBuilder;
import com.daqem.arc.api.action.data.IActionDataType;
import com.daqem.arc.api.player.ArcServerPlayer;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

/**
 * Arc action data for a player outside an Arc event. Quest conditions, Arc rewards and the quest completion action all
 * start from it, so a condition sees the same data wherever Questlines runs it.
 */
public final class PlayerActionData {

    private PlayerActionData() {
    }

    /**
     * A builder holding the player's world, position, the block there, the player as entity and the main hand item.
     * {@code type} is the action to send it to, or null when it is only evaluated.
     */
    public static ActionDataBuilder builder(ArcServerPlayer arcPlayer, @Nullable IActionType<?> type) {
        ServerPlayer player = arcPlayer.arc$getServerPlayer();
        return new ActionDataBuilder(arcPlayer, type)
                .withData(IActionDataType.WORLD, player.level())
                .withData(IActionDataType.BLOCK_POSITION, player.blockPosition())
                .withData(IActionDataType.BLOCK_STATE, player.level().getBlockState(player.blockPosition()))
                .withData(IActionDataType.ENTITY, player)
                .withData(IActionDataType.ITEM_STACK, player.getMainHandItem())
                .withData(IActionDataType.ITEM, player.getMainHandItem().getItem());
    }
}
