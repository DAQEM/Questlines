package com.daqem.questlines.block;

import com.daqem.knot.Knot;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.engine.QuestEngine;
import com.daqem.questlines.engine.QuestStates;
import com.daqem.questlines.network.ClientboundBlockScreenPacket;
import com.daqem.questlines.progress.PlayerQuestData;
import com.daqem.questlines.progress.QuestState;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

/**
 * Shows a questline or the repeating ("daily") quests on its front; right-click opens the quest book there.
 */
public class QuestBoardBlock extends FacingQuestBlock {

    public QuestBoardBlock(Properties properties) {
        super(WorldBlockType.QUEST_BOARD, properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new QuestBoardBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() ? null : createTickerHelper(type, QuestlinesBlocks.QUEST_BOARD_ENTITY.get(), QuestBoardBlockEntity::serverTick);
    }

    @Override
    protected InteractionResult use(ServerPlayer player, QuestBlockEntity block) {
        QuestBoardBlockEntity board = (QuestBoardBlockEntity) block;
        if (board.isDaily()) {
            Identifier quest = firstDaily(player, board);
            if (quest == null) {
                player.sendOverlayMessage(WorldBlocks.text("board.no_daily", "No repeating quests right now").withStyle(ChatFormatting.YELLOW));
                return InteractionResult.CONSUME;
            }
            Knot.NETWORKING.sendToPlayer(player, new ClientboundBlockScreenPacket(ClientboundBlockScreenPacket.Action.OPEN_QUEST, board.getBlockPos(), Optional.of(quest)));
            return InteractionResult.CONSUME;
        }
        Identifier questline = board.settingId(WorldBlockSettings.QUESTLINE);
        if (questline == null || QuestBook.get().questline(questline) == null) {
            player.sendOverlayMessage(WorldBlocks.text("not_configured", "This block is not set up yet").withStyle(ChatFormatting.YELLOW));
            return InteractionResult.CONSUME;
        }
        Knot.NETWORKING.sendToPlayer(player, new ClientboundBlockScreenPacket(ClientboundBlockScreenPacket.Action.OPEN_QUESTLINE, board.getBlockPos(), Optional.of(questline)));
        return InteractionResult.CONSUME;
    }

    /** The first visible repeating quest, preferring one the player can work on. */
    private static @Nullable Identifier firstDaily(ServerPlayer player, QuestBoardBlockEntity board) {
        QuestBook book = QuestBook.get();
        PlayerQuestData data = QuestEngine.data(player);
        Identifier fallback = null;
        for (Identifier id : board.daily()) {
            Quest quest = book.quest(id);
            if (quest == null || !QuestStates.isVisible(book, data, quest)) {
                continue;
            }
            QuestState state = QuestStates.state(book, data, quest);
            if (state == QuestState.ACTIVE || state == QuestState.AVAILABLE || state == QuestState.COMPLETED) {
                return id;
            }
            if (fallback == null) {
                fallback = id;
            }
        }
        return fallback;
    }
}
