package com.daqem.questlines.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import org.jetbrains.annotations.Nullable;

/** The requirement of a Quest Barrier: a quest to complete or a stage to hold. */
public class QuestBarrierBlockEntity extends QuestBlockEntity {

    private @Nullable String key;

    public QuestBarrierBlockEntity(BlockPos pos, BlockState state) {
        super(QuestlinesBlocks.QUEST_BARRIER_ENTITY.get(), WorldBlockType.QUEST_BARRIER, pos, state);
    }

    /** {@code quest:<id>} or {@code stage:<name>}, or null when the barrier is not set up (solid for everyone). */
    public @Nullable String key() {
        return key;
    }

    private void refreshKey() {
        key = WorldBlockSettings.barrierKey(settings());
        if (level != null && !level.isClientSide()) {
            BarrierAccess.register(key);
        }
    }

    @Override
    public void setLevel(Level level) {
        super.setLevel(level);
        refreshKey();
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        refreshKey();
    }

    @Override
    protected void settingsChanged() {
        refreshKey();
    }
}
