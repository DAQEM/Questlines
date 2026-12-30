package com.daqem.questlines.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A wall that players walk through once they completed a quest or hold a stage, or with the
 * {@code questlines.barrier.bypass} permission. It stays solid for everyone else and for mobs. A disabled barrier is
 * solid for everyone but players with the bypass permission.
 */
public class QuestBarrierBlock extends QuestBlock {

    public QuestBarrierBlock(Properties properties) {
        super(WorldBlockType.QUEST_BARRIER, properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new QuestBarrierBlockEntity(pos, state);
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (context instanceof EntityCollisionContext entityContext && entityContext.getEntity() instanceof Player player
                && level.getBlockEntity(pos) instanceof QuestBarrierBlockEntity barrier
                && BarrierAccess.canPass(player, barrier.key())) {
            return Shapes.empty();
        }
        return Shapes.block();
    }

    /** Whether this entity walks through the barrier at this position. */
    public static boolean canPass(BlockGetter level, BlockPos pos, Entity entity) {
        return entity instanceof Player player && level.getBlockEntity(pos) instanceof QuestBarrierBlockEntity barrier
                && BarrierAccess.canPass(player, barrier.key());
    }

    @Override
    protected boolean skipRendering(BlockState state, BlockState neighborState, Direction direction) {
        return neighborState.is(this) || super.skipRendering(state, neighborState, direction);
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state) {
        return true;
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return 1.0F;
    }
}
