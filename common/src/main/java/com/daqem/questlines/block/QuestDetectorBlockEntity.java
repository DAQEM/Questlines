package com.daqem.questlines.block;

import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.objective.CustomObjective;
import com.daqem.questlines.book.objective.Objective;
import com.daqem.questlines.engine.QuestEngine;
import com.daqem.questlines.engine.QuestStates;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * Settings and logic of a Quest Detector. In signal mode it checks its target every few ticks; while the owner is
 * offline the last signal stays.
 */
public class QuestDetectorBlockEntity extends QuestBlockEntity {

    private static final int CHECK_TICKS = 10;

    public QuestDetectorBlockEntity(BlockPos pos, BlockState state) {
        super(QuestlinesBlocks.QUEST_DETECTOR_ENTITY.get(), WorldBlockType.QUEST_DETECTOR, pos, state);
    }

    public boolean isTriggerMode() {
        return setting(WorldBlockSettings.MODE).equals(WorldBlockSettings.MODE_TRIGGER);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, QuestDetectorBlockEntity detector) {
        if (state.getValue(QuestDetectorBlock.TRIGGER) != detector.isTriggerMode()) {
            level.setBlock(pos, state.setValue(QuestDetectorBlock.TRIGGER, detector.isTriggerMode()).setValue(QuestDetectorBlock.POWERED, false), Block.UPDATE_ALL);
            return;
        }
        if (detector.isTriggerMode() || (level.getGameTime() + Math.floorMod(pos.hashCode(), CHECK_TICKS)) % CHECK_TICKS != 0) {
            return;
        }
        Boolean completed = detector.targetCompleted((ServerLevel) level);
        boolean powered = completed == null ? state.getValue(QuestDetectorBlock.POWERED) : completed;
        if (!detector.worldBlockType().enabled()) {
            powered = false;
        }
        if (powered != state.getValue(QuestDetectorBlock.POWERED)) {
            level.setBlock(pos, state.setValue(QuestDetectorBlock.POWERED, powered), Block.UPDATE_ALL);
        }
    }

    /** Whether the target completed the quest, or null when there is no target to check (owner offline). */
    private @Nullable Boolean targetCompleted(ServerLevel level) {
        Quest quest = quest();
        if (quest == null) {
            return false;
        }
        ServerPlayer target = target(level);
        if (target == null) {
            return setting(WorldBlockSettings.TARGET).equals(WorldBlockSettings.TARGET_NEAREST) ? false : null;
        }
        return QuestStates.isCompleted(QuestEngine.data(target), quest.id());
    }

    private @Nullable ServerPlayer target(ServerLevel level) {
        if (setting(WorldBlockSettings.TARGET).equals(WorldBlockSettings.TARGET_NEAREST)) {
            int radius = Math.max(1, settingInt(WorldBlockSettings.RADIUS));
            return level.getNearestPlayer(worldPosition.getX() + 0.5, worldPosition.getY() + 0.5, worldPosition.getZ() + 0.5,
                    radius, EntitySelector.NO_SPECTATORS) instanceof ServerPlayer player ? player : null;
        }
        return owner() == null ? null : level.getServer().getPlayerList().getPlayer(owner());
    }

    /** A rising redstone edge in trigger mode: completes the custom objective for the target. */
    void pulse() {
        if (!worldBlockType().enabled() || !(level instanceof ServerLevel serverLevel)) {
            return;
        }
        Quest quest = quest();
        ServerPlayer target = target(serverLevel);
        if (quest == null || target == null) {
            return;
        }
        Objective objective = objective(quest, setting(WorldBlockSettings.OBJECTIVE));
        if (objective != null) {
            QuestEngine.addProgress(target, quest.id(), objective.id(), objective.count());
        }
    }

    /** The named custom objective, or the quest's first custom objective when no name is set. */
    static @Nullable Objective objective(Quest quest, String id) {
        for (Objective objective : quest.objectives()) {
            if (objective instanceof CustomObjective && (id.isEmpty() || objective.id().equals(id))) {
                return objective;
            }
        }
        return null;
    }

    @Override
    protected @Nullable Component validate(QuestBook book, Map<String, String> merged) {
        if (!WorldBlockSettings.value(WorldBlockSettings.DETECTOR, merged, WorldBlockSettings.MODE).equals(WorldBlockSettings.MODE_TRIGGER)) {
            return null;
        }
        String questId = merged.get(WorldBlockSettings.QUEST);
        Quest quest = questId == null ? null : book.quest(Identifier.parse(questId));
        if (quest == null) {
            return null;
        }
        String objective = merged.getOrDefault(WorldBlockSettings.OBJECTIVE, "");
        if (objective(quest, objective) == null) {
            return WorldBlocks.text("detector.no_custom", "Trigger mode needs a custom objective in %s", quest.id().toString());
        }
        return null;
    }
}
