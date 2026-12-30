package com.daqem.questlines.client.render;

import com.daqem.questlines.block.FacingQuestBlock;
import com.daqem.questlines.block.QuestBoardBlockEntity;
import com.daqem.questlines.block.WorldBlockSettings;
import com.daqem.questlines.client.data.ClientQuestData;
import com.daqem.questlines.client.gui.GuiUtil;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.network.view.QuestlineView;
import com.daqem.questlines.progress.QuestState;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Writes the board's questline (or the repeating quests) on its front, with the state of each quest for the player
 * looking at it. Only quests the player can see in the book are listed.
 */
public class QuestBoardRenderer implements BlockEntityRenderer<QuestBoardBlockEntity, QuestBoardRenderer.State> {

    /** Font units across the face. */
    private static final float UNITS = 128.0F;
    /** Lines below the progress line; more do not fit on the paper. */
    private static final int MAX_LINES = 7;
    /** Left edge of the paper in the front texture, past its frame and pins. */
    private static final int PAPER_X = 18;
    private static final int TITLE_COLOR = 0xFF4A2508;
    private static final int TEXT_COLOR = 0xFF2E2112;

    private final Font font;

    public QuestBoardRenderer(BlockEntityRendererProvider.Context context) {
        this.font = context.font();
    }

    public static class State extends BlockEntityRenderState {
        Direction facing = Direction.NORTH;
        int light;
        @Nullable FormattedCharSequence title;
        final List<FormattedCharSequence> lines = new ArrayList<>();
        final List<Integer> colors = new ArrayList<>();
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(QuestBoardBlockEntity board, State state, float partialTicks, Vec3 cameraPosition,
                                   ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(board, state, partialTicks, cameraPosition, breakProgress);
        state.facing = board.getBlockState().getValue(FacingQuestBlock.FACING);
        state.light = board.getLevel() == null ? LightCoordsUtil.FULL_BRIGHT
                : LightCoordsUtil.getLightCoords(board.getLevel(), board.getBlockPos().relative(state.facing));
        state.lines.clear();
        state.colors.clear();
        state.title = null;
        if (!board.worldBlockType().enabled(board.getLevel())) {
            return;
        }
        List<QuestView> quests;
        Component title;
        if (board.isDaily()) {
            title = Component.translatable("questlines.block.board.daily");
            quests = new ArrayList<>();
            for (Identifier id : board.daily()) {
                QuestView quest = ClientQuestData.quest(id);
                if (quest != null) {
                    quests.add(quest);
                }
            }
        } else {
            Identifier lineId = board.settingId(WorldBlockSettings.QUESTLINE);
            QuestlineView line = lineId == null ? null : ClientQuestData.questline(lineId);
            if (line == null) {
                return;
            }
            title = line.title();
            quests = ClientQuestData.questsIn(lineId);
        }
        int width = (int) UNITS - 2 * PAPER_X;
        state.title = GuiUtil.ellipsize(font, title, width);
        int done = 0;
        for (QuestView quest : quests) {
            if (ClientQuestData.state(quest.id()).isDone()) {
                done++;
            }
        }
        state.lines.add(GuiUtil.ellipsize(font, Component.translatable("questlines.block.board.progress", done, quests.size()), width));
        state.colors.add(0xFF6B5A3A);
        for (QuestView quest : quests) {
            if (state.lines.size() > MAX_LINES) {
                break;
            }
            QuestState questState = ClientQuestData.state(quest.id());
            Component line = Component.literal(WorldBlockRenderers.symbol(questState) + " ").append(quest.title());
            state.lines.add(GuiUtil.ellipsize(font, line, width));
            state.colors.add(color(questState));
        }
    }


    private static int color(QuestState state) {
        return switch (state) {
            case COMPLETED, CLAIMED -> 0xFF2F6B12;
            case ACTIVE -> TEXT_COLOR;
            case AVAILABLE -> 0xFF1D4E7A;
            case FAILED, EXCLUDED -> 0xFF8A1C1C;
            case LOCKED -> 0xFF7A6E5C;
        };
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        if (state.title == null) {
            return;
        }
        poseStack.pushPose();
        WorldBlockRenderers.toFrontFace(poseStack, state.facing);
        float scale = 1.0F / UNITS;
        poseStack.translate(-0.5F, 0.5F, 0.0F);
        poseStack.scale(scale, -scale, scale);
        float y = 5;
        collector.submitText(poseStack, (UNITS - font.width(state.title)) / 2, y, state.title, false, Font.DisplayMode.POLYGON_OFFSET,
                state.light, TITLE_COLOR, 0, 0);
        y = 28;
        for (int i = 0; i < state.lines.size(); i++) {
            collector.submitText(poseStack, PAPER_X, y, state.lines.get(i), false, Font.DisplayMode.POLYGON_OFFSET,
                    state.light, state.colors.get(i), 0, 0);
            y += 10;
        }
        poseStack.popPose();
    }
}
