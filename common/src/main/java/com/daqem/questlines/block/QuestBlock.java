package com.daqem.questlines.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/**
 * Base of the world blocks. Remembers who placed the block, and turns a use of a disabled block into a message.
 */
public abstract class QuestBlock extends BaseEntityBlock {

    private final WorldBlockType type;

    protected QuestBlock(WorldBlockType type, Properties properties) {
        super(properties);
        this.type = type;
    }

    public WorldBlockType worldBlockType() {
        return type;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity by, ItemStack itemStack) {
        super.setPlacedBy(level, pos, state, by, itemStack);
        if (by instanceof ServerPlayer player && level.getBlockEntity(pos) instanceof QuestBlockEntity block) {
            block.setOwner(player);
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            return InteractionResult.SUCCESS;
        }
        if (!type.enabled()) {
            WorldBlocks.disabledMessage(serverPlayer);
            return InteractionResult.CONSUME;
        }
        if (!(level.getBlockEntity(pos) instanceof QuestBlockEntity block)) {
            return InteractionResult.PASS;
        }
        return use(serverPlayer, block);
    }

    /** Right-click with an empty hand on an enabled block, on the server. */
    protected InteractionResult use(ServerPlayer player, QuestBlockEntity block) {
        return InteractionResult.PASS;
    }
}
