package com.daqem.questlines.client.render;

import com.daqem.knot.Knot;
import com.daqem.questlines.block.QuestlinesBlocks;
import com.daqem.questlines.progress.QuestState;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.core.Direction;

/** Registers the block entity renderers of the world blocks, and their shared helpers. */
public final class WorldBlockRenderers {

    private WorldBlockRenderers() {
    }

    public static void init() {
        Knot.BLOCK_ENTITY_RENDERER_REGISTRY.bind(QuestlinesBlocks.QUEST_BOARD_ENTITY, QuestBoardRenderer::new);
        Knot.BLOCK_ENTITY_RENDERER_REGISTRY.bind(QuestlinesBlocks.QUEST_DISPLAY_ENTITY, QuestDisplayRenderer::new);
    }

    /**
     * Moves the pose onto the block's front face, just in front of it: x to the viewer's right, y up, origin at the
     * face's centre.
     */
    static void toFrontFace(PoseStack poseStack, Direction facing) {
        poseStack.translate(0.5F, 0.5F, 0.5F);
        poseStack.rotateDegrees(Axis.YP, -facing.toYRot());
        poseStack.translate(0.0F, 0.0F, 0.5F + 1.0F / 256.0F);
    }

    /** A short symbol for a quest state. */
    static String symbol(QuestState state) {
        return switch (state) {
            case COMPLETED, CLAIMED -> "✔";
            case ACTIVE -> "▶";
            case AVAILABLE -> "!";
            case FAILED, EXCLUDED -> "✖";
            case LOCKED -> "•";
        };
    }
}
