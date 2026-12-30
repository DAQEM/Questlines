package com.daqem.questlines.item;

import com.daqem.knot.Knot;
import com.daqem.questlines.block.QuestBlock;
import com.daqem.questlines.block.WorldBlocks;
import com.daqem.questlines.network.ClientboundOpenBookPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

import java.util.Optional;

/**
 * Physical Quest Book item that opens the quest book screen on right-click.
 */
public class QuestBookItem extends Item {

    public QuestBookItem(Properties properties) {
        super(properties);
    }

    /** Sneak-use on a world block opens its configuration screen. */
    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null || !player.isSecondaryUseActive()
                || !(context.getLevel().getBlockState(context.getClickedPos()).getBlock() instanceof QuestBlock)) {
            return InteractionResult.PASS;
        }
        if (player instanceof ServerPlayer serverPlayer) {
            WorldBlocks.openConfig(serverPlayer, context.getClickedPos());
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer serverPlayer) {
            Knot.NETWORKING.sendToPlayer(serverPlayer, new ClientboundOpenBookPacket(Optional.empty()));
            player.awardStat(Stats.ITEM_USED.get(this));
        }
        return InteractionResult.SUCCESS;
    }
}
