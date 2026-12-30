package com.daqem.questlines.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** Settings of a Quest Display: the quest and the panel size. */
public class QuestDisplayBlockEntity extends QuestBlockEntity {

    public QuestDisplayBlockEntity(BlockPos pos, BlockState state) {
        super(QuestlinesBlocks.QUEST_DISPLAY_ENTITY.get(), WorldBlockType.QUEST_DISPLAY, pos, state);
    }

    public int panelWidth() {
        return Math.clamp(settingInt(WorldBlockSettings.WIDTH), 1, 4);
    }

    public int panelHeight() {
        return Math.clamp(settingInt(WorldBlockSettings.HEIGHT), 1, 4);
    }
}
