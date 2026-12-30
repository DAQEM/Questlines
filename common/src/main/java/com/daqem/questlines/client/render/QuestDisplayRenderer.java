package com.daqem.questlines.client.render;

import com.daqem.questlines.block.FacingQuestBlock;
import com.daqem.questlines.block.QuestDisplayBlockEntity;
import com.daqem.questlines.block.WorldBlockSettings;
import com.daqem.questlines.client.data.ClientQuestData;
import com.daqem.questlines.client.gui.GuiUtil;
import com.daqem.questlines.network.view.ObjectiveView;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.progress.QuestState;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Draws a Quest Display's panel: the quest's icon, title and state, and a progress bar per objective, as the player
 * looking at it sees them. The panel covers {@code width} by {@code height} blocks, growing right and up from the block.
 */
public class QuestDisplayRenderer implements BlockEntityRenderer<QuestDisplayBlockEntity, QuestDisplayRenderer.State> {

    /** Font units along the shorter side of the panel. */
    private static final float UNITS = 100.0F;
    private static final int BACKGROUND = 0xF0101418;
    private static final int BORDER = 0xFF3C4654;
    private static final int BAR_BACK = 0xFF2A3038;
    private static final int BAR_FILL = 0xFFE0A030;
    private static final int BAR_DONE = 0xFF5CB040;
    /** Depth between stacked layers, in font units. */
    private static final float LAYER = 0.15F;

    private final Font font;
    private final ItemModelResolver itemModelResolver;

    public QuestDisplayRenderer(BlockEntityRendererProvider.Context context) {
        this.font = context.font();
        this.itemModelResolver = context.itemModelResolver();
    }

    record Line(FormattedCharSequence text, FormattedCharSequence amount, float fraction, boolean done) {
    }

    public static class State extends BlockEntityRenderState {
        Direction facing = Direction.NORTH;
        int width = 1;
        int height = 1;
        boolean enabled;
        @Nullable FormattedCharSequence title;
        @Nullable FormattedCharSequence status;
        int statusColor;
        final List<Line> lines = new ArrayList<>();
        final ItemStackRenderState icon = new ItemStackRenderState();
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public boolean shouldRenderOffScreen() {
        // A large panel reaches past the block's own bounds.
        return true;
    }

    @Override
    public void extractRenderState(QuestDisplayBlockEntity display, State state, float partialTicks, Vec3 cameraPosition,
                                   ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(display, state, partialTicks, cameraPosition, breakProgress);
        state.facing = display.getBlockState().getValue(FacingQuestBlock.FACING);
        state.width = display.panelWidth();
        state.height = display.panelHeight();
        state.enabled = display.worldBlockType().enabled(display.getLevel());
        state.lines.clear();
        state.icon.clear();
        state.title = null;
        state.status = null;
        if (!state.enabled) {
            return;
        }
        float units = UNITS / Math.min(state.width, state.height);
        int innerWidth = (int) (units * state.width) - 8;
        Identifier id = display.settingId(WorldBlockSettings.QUEST);
        QuestView quest = id == null ? null : ClientQuestData.quest(id);
        if (quest == null) {
            state.title = Component.literal(id == null ? "-" : "???").getVisualOrderText();
            return;
        }
        quest.icon().ifPresent(icon -> itemModelResolver.updateForTopItem(state.icon, icon.create(), ItemDisplayContext.GUI,
                display.getLevel(), null, 0));
        int titleWidth = innerWidth - (state.icon.isEmpty() ? 0 : 14);
        state.title = GuiUtil.ellipsize(font, quest.title(), titleWidth);
        QuestState questState = ClientQuestData.state(quest.id());
        state.status = GuiUtil.ellipsize(font, Component.translatable("questlines.block.display.state." + questState.name().toLowerCase(Locale.ROOT)), innerWidth);
        state.statusColor = switch (questState) {
            case COMPLETED, CLAIMED -> 0xFF7FD860;
            case ACTIVE -> 0xFFE8C060;
            case AVAILABLE -> 0xFF70B8F0;
            case FAILED, EXCLUDED -> 0xFFF06060;
            case LOCKED -> 0xFF9098A0;
        };
        if (quest.detailsHidden()) {
            return;
        }
        for (int i = 0; i < quest.objectives().size(); i++) {
            ObjectiveView objective = quest.objectives().get(i);
            if (!ClientQuestData.isObjectiveUnlocked(quest, i)) {
                continue;
            }
            int count = Math.min(objective.count(), ClientQuestData.count(quest.id(), objective.id()));
            boolean done = count >= objective.count() || questState.isDone();
            if (questState.isDone()) {
                count = objective.count();
            }
            Component amount = objective.progress(count);
            int amountWidth = font.width(amount) + 4;
            state.lines.add(new Line(GuiUtil.ellipsize(font, objective.text(), innerWidth - amountWidth), amount.getVisualOrderText(),
                    objective.count() == 0 ? 1.0F : (float) count / objective.count(), done));
        }
    }


    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        if (!state.enabled || state.title == null) {
            return;
        }
        float units = UNITS / Math.min(state.width, state.height);
        float panelWidth = units * state.width;
        float panelHeight = units * state.height;
        int light = LightCoordsUtil.FULL_BRIGHT;
        poseStack.pushPose();
        WorldBlockRenderers.toFrontFace(poseStack, state.facing);
        // Top-left corner of the panel: the block's left edge, height - 1 blocks above its top.
        poseStack.translate(-0.5F, state.height - 0.5F, 0.0F);
        float scale = 1.0F / units;
        poseStack.scale(scale, -scale, scale);
        collector.submitTextBackground(poseStack, 0, 0, panelWidth, panelHeight, BORDER, Font.DisplayMode.POLYGON_OFFSET, light);
        // Each layer sits a hair in front of the previous one so they do not z-fight.
        poseStack.translate(0.0F, 0.0F, LAYER);
        collector.submitTextBackground(poseStack, 1, 1, panelWidth - 1, panelHeight - 1, BACKGROUND, Font.DisplayMode.POLYGON_OFFSET, light);
        poseStack.translate(0.0F, 0.0F, LAYER);

        float x = 4;
        float y = 4;
        if (!state.icon.isEmpty()) {
            poseStack.pushPose();
            poseStack.translate(x + 6, y + 5, 2.0F);
            poseStack.scale(12.0F, -12.0F, 0.5F);
            state.icon.submit(poseStack, collector, light, OverlayTexture.NO_OVERLAY, 0);
            poseStack.popPose();
            x += 14;
        }
        collector.submitText(poseStack, x, y + 1, state.title, false, Font.DisplayMode.POLYGON_OFFSET, light, 0xFFFFFFFF, 0, 0);
        y += 13;
        if (state.status != null) {
            collector.submitText(poseStack, 4, y, state.status, false, Font.DisplayMode.POLYGON_OFFSET, light, state.statusColor, 0, 0);
            y += 12;
        }
        for (Line line : state.lines) {
            if (y + 13 > panelHeight - 2) {
                break;
            }
            collector.submitText(poseStack, 4, y, line.text(), false, Font.DisplayMode.POLYGON_OFFSET, light,
                    line.done() ? 0xFFB8E0A8 : 0xFFE0E0E0, 0, 0);
            collector.submitText(poseStack, panelWidth - 4 - font.width(line.amount()), y, line.amount(), false,
                    Font.DisplayMode.POLYGON_OFFSET, light, 0xFFA0A8B0, 0, 0);
            float barY = y + 9.5F;
            float barWidth = panelWidth - 8;
            collector.submitTextBackground(poseStack, 4, barY, 4 + barWidth, barY + 2, BAR_BACK, Font.DisplayMode.POLYGON_OFFSET, light);
            if (line.fraction() > 0) {
                poseStack.pushPose();
                poseStack.translate(0.0F, 0.0F, LAYER);
                collector.submitTextBackground(poseStack, 4, barY, 4 + barWidth * Math.min(1.0F, line.fraction()), barY + 2,
                        line.done() ? BAR_DONE : BAR_FILL, Font.DisplayMode.POLYGON_OFFSET, light);
                poseStack.popPose();
            }
            y += 14;
        }
        poseStack.popPose();
    }
}
