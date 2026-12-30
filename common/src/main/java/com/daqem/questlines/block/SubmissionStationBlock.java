package com.daqem.questlines.block;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * Hands in items and fluids from hoppers and pipes for its owner's quests. Right-click shows who it works for;
 * sneak-right-click with an empty hand switches between the owner and the owner's team.
 */
public class SubmissionStationBlock extends QuestBlock {

    public SubmissionStationBlock(Properties properties) {
        super(WorldBlockType.SUBMISSION_STATION, properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SubmissionStationBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() ? null : createTickerHelper(type, QuestlinesBlocks.SUBMISSION_STATION_ENTITY.get(), SubmissionStationBlockEntity::serverTick);
    }

    @Override
    protected InteractionResult use(ServerPlayer player, QuestBlockEntity block) {
        SubmissionStationBlockEntity station = (SubmissionStationBlockEntity) block;
        if (player.isSecondaryUseActive() && WorldBlocks.canConfigure(player, station)) {
            Component problem = station.apply(Map.of(WorldBlockSettings.BINDING, station.isTeamBound()
                    ? WorldBlockSettings.BINDING_PLAYER : WorldBlockSettings.BINDING_TEAM));
            if (problem != null) {
                player.sendSystemMessage(problem.copy().withStyle(ChatFormatting.RED));
                return InteractionResult.CONSUME;
            }
        }
        player.sendOverlayMessage(status(station));
        return InteractionResult.CONSUME;
    }

    private static Component status(SubmissionStationBlockEntity station) {
        String owner = station.ownerName().isEmpty() ? "?" : station.ownerName();
        if (station.isTeamBound()) {
            String team = station.team() == null ? "?" : station.team();
            return WorldBlocks.text("station.team", "Hands in for %s's team (%s)", owner, team).withStyle(ChatFormatting.GOLD);
        }
        return WorldBlocks.text("station.player", "Hands in for %s", owner).withStyle(ChatFormatting.GOLD);
    }
}
