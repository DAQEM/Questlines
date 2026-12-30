package com.daqem.questlines.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.redstone.Orientation;
import org.jetbrains.annotations.Nullable;

/**
 * Emits a redstone signal of 15 while its target has completed a quest ({@code mode: signal}), or completes a
 * {@code custom} objective of the quest for its target on a rising redstone edge ({@code mode: trigger}). The target is
 * the block's owner, or the nearest player within {@code radius} blocks.
 */
public class QuestDetectorBlock extends QuestBlock {

    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;
    public static final BooleanProperty TRIGGERED = BlockStateProperties.TRIGGERED;
    /** The block is in trigger mode: it reads redstone instead of emitting it. */
    public static final BooleanProperty TRIGGER = BooleanProperty.create("trigger");

    public QuestDetectorBlock(Properties properties) {
        super(WorldBlockType.QUEST_DETECTOR, properties);
        registerDefaultState(stateDefinition.any().setValue(POWERED, false).setValue(TRIGGERED, false).setValue(TRIGGER, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(POWERED, TRIGGERED, TRIGGER);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new QuestDetectorBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() ? null : createTickerHelper(type, QuestlinesBlocks.QUEST_DETECTOR_ENTITY.get(), QuestDetectorBlockEntity::serverTick);
    }

    @Override
    protected boolean isSignalSource(BlockState state) {
        return !state.getValue(TRIGGER);
    }

    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return !state.getValue(TRIGGER) && state.getValue(POWERED) ? 15 : 0;
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, @Nullable Orientation orientation, boolean movedByPiston) {
        if (!(level instanceof ServerLevel) || !state.getValue(TRIGGER)) {
            return;
        }
        boolean signal = level.hasNeighborSignal(pos);
        boolean triggered = state.getValue(TRIGGERED);
        if (signal && !triggered) {
            level.setBlock(pos, state.setValue(TRIGGERED, true), Block.UPDATE_CLIENTS);
            if (level.getBlockEntity(pos) instanceof QuestDetectorBlockEntity detector) {
                detector.pulse();
            }
        } else if (!signal && triggered) {
            level.setBlock(pos, state.setValue(TRIGGERED, false), Block.UPDATE_CLIENTS);
        }
    }
}
