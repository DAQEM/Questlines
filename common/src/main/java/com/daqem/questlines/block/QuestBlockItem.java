package com.daqem.questlines.block;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;

/** Places a world block unless the server disabled it. */
public class QuestBlockItem extends BlockItem {

    private final WorldBlockType type;

    public QuestBlockItem(QuestBlock block, Properties properties) {
        super(block, properties);
        this.type = block.worldBlockType();
    }

    @Override
    public InteractionResult place(BlockPlaceContext context) {
        if (!type.enabled(context.getLevel())) {
            if (context.getPlayer() instanceof ServerPlayer player) {
                WorldBlocks.disabledMessage(player);
            }
            return InteractionResult.FAIL;
        }
        return super.place(context);
    }
}
