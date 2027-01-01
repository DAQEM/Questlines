package com.daqem.questlines.block;

import com.daqem.knot.Knot;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.engine.QuestEngine;
import com.daqem.questlines.engine.QuestStates;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.network.ClientboundBlockScreenPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Optional;

/**
 * An in-world panel that shows one quest's objectives and progress, for the player looking at it. The panel can be
 * made up to 4 by 4 blocks large with its {@code width} and {@code height} settings; it grows to the right and up.
 */
public class QuestDisplayBlock extends FacingQuestBlock {

    public QuestDisplayBlock(Properties properties) {
        super(WorldBlockType.QUEST_DISPLAY, properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new QuestDisplayBlockEntity(pos, state);
    }

    @Override
    protected InteractionResult use(ServerPlayer player, QuestBlockEntity block) {
        Quest quest = block.quest();
        if (quest == null) {
            player.sendOverlayMessage(WorldBlocks.text("not_configured", "This block is not set up yet").withStyle(ChatFormatting.YELLOW));
            return InteractionResult.CONSUME;
        }
        if (!QuestStates.isVisible(QuestBook.get(), QuestEngine.data(player), quest)) {
            return InteractionResult.CONSUME;
        }
        Knot.NETWORKING.sendToPlayer(player, new ClientboundBlockScreenPacket(ClientboundBlockScreenPacket.Action.OPEN_QUEST,
                block.getBlockPos(), Optional.of(quest.id())));
        return InteractionResult.CONSUME;
    }
}
