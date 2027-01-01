package com.daqem.questlines.client.gui.hud;

import com.daqem.questlines.client.config.HudAnchor;
import com.daqem.questlines.client.config.QuestlinesClientConfig;
import com.daqem.questlines.client.data.ClientQuestData;
import com.daqem.questlines.client.gui.GuiUtil;
import com.daqem.questlines.client.gui.Theme;
import com.daqem.questlines.client.gui.theme.ThemeColor;
import com.daqem.questlines.client.gui.theme.ThemeDefinition;
import com.daqem.questlines.client.gui.theme.ThemeManager;
import com.daqem.questlines.client.gui.theme.ThemeSprite;
import com.daqem.questlines.client.gui.book.QuestBookScreen;
import com.daqem.questlines.network.view.ObjectiveView;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.progress.QuestState;
import com.daqem.uilib.gui.hud.HudEditorScreen;
import com.daqem.uilib.gui.hud.HudElement;
import com.daqem.uilib.gui.hud.HudPlacement;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.effect.MobEffectInstance;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Compact tracker listing the objectives of pinned quests. Placement and looks come from {@link QuestlinesClientConfig}
 * and can be adjusted visually via UILib's {@link HudEditorScreen}.
 */
public final class PinnedQuestsHud {

    private static final int MAX_WIDTH = 150;
    private static final int PAD = 4;

    private PinnedQuestsHud() {
    }

    public static void render(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || !QuestlinesClientConfig.HUD_ENABLED.get() || minecraft.gui.hud.isHidden() || minecraft.gui.hud.getDebugOverlay().showDebugScreen()
                || minecraft.gui.screen() instanceof QuestBookScreen || minecraft.gui.screen() instanceof HudEditorScreen) {
            return;
        }
        Layout layout = themed(() -> buildLayout(minecraft.font, false));
        if (layout == null) {
            return;
        }

        HudPlacement placement = QuestlinesHudEditor.currentPlacement();
        HudAnchor anchor = QuestlinesClientConfig.HUD_ANCHOR.get();
        if (anchor == HudAnchor.TOP_RIGHT) {
            int offset = effectOffset(player);
            if (offset > 0) {
                placement = new HudPlacement(placement.horizontal(), placement.vertical(),
                        placement.offsetX(), placement.offsetY() + offset,
                        placement.scale(), placement.opacity(), placement.visible());
            }
        }
        boolean accentLeft = placement.horizontal() == HudPlacement.Anchor.END;
        HudElement element = new HudElement(
                Component.translatable("questlines.hud.editor_label"),
                layout.boxWidth, layout.boxHeight, placement,
                (g, opacity) -> themed(() -> drawBox(g, minecraft.font, layout, opacity, accentLeft)),
                p -> {
                });
        element.draw(graphics, graphics.guiWidth(), graphics.guiHeight(), placement);
    }

    /** Builds a live (or sample preview) {@link HudElement} for UILib's {@link HudEditorScreen}. */
    static HudElement editorElement(Font font, HudPlacement placement, Consumer<HudPlacement> save) {
        Layout layout = themed(() -> buildLayout(font, true));
        return new HudElement(
                Component.translatable("questlines.hud.editor_label"),
                layout.boxWidth, layout.boxHeight, placement,
                (g, opacity) -> themed(() -> drawBox(g, font, layout, opacity, QuestlinesClientConfig.HUD_ANCHOR.get().isRight())),
                save);
    }

    /** Runs with the book's theme active, for the HUD colors. */
    private static <T> T themed(Supplier<T> action) {
        ThemeDefinition previous = Theme.enter(ThemeManager.forBook());
        try {
            return action.get();
        } finally {
            Theme.restore(previous);
        }
    }

    private static void themed(Runnable action) {
        themed(() -> {
            action.run();
            return null;
        });
    }

    /** The text size setting, which scales the HUD on top of its own scale. */
    private static float textScale() {
        return (float) Math.clamp(QuestlinesClientConfig.TEXT_SCALE.get(), 0.5, 2.0);
    }

    private static @Nullable Layout buildLayout(Font font, boolean fallbackPreview) {
        int text = Theme.color(ThemeColor.HUD_TEXT);
        int textDim = Theme.color(ThemeColor.HUD_TEXT_DIM);
        int textDone = Theme.color(ThemeColor.HUD_TEXT_DONE);
        int textClaim = Theme.color(ThemeColor.HUD_TEXT_CLAIM);
        int accent = Theme.color(ThemeColor.HUD_ACCENT);
        List<QuestView> quests = new ArrayList<>();
        Set<Identifier> added = new HashSet<>();
        for (QuestView quest : ClientQuestData.pinned()) {
            QuestState state = ClientQuestData.state(quest.id());
            boolean claimable = state == QuestState.COMPLETED && !quest.autoClaim() && QuestlinesClientConfig.HUD_SHOW_CLAIMABLE.get();
            if ((state == QuestState.ACTIVE || claimable) && added.add(quest.id())) {
                quests.add(quest);
            }
        }
        boolean anyAutoTracked = false;
        if (QuestlinesClientConfig.HUD_AUTO_TRACK.get()) {
            for (QuestView quest : ClientQuestData.recentProgressed()) {
                QuestState state = ClientQuestData.state(quest.id());
                boolean claimable = state == QuestState.COMPLETED && !quest.autoClaim() && QuestlinesClientConfig.HUD_SHOW_CLAIMABLE.get();
                if ((state == QuestState.ACTIVE || claimable) && added.add(quest.id())) {
                    quests.add(quest);
                    anyAutoTracked = true;
                }
            }
        }
        List<Line> lines = new ArrayList<>();
        if (quests.isEmpty()) {
            if (!fallbackPreview) {
                return null;
            }
            lines.add(new Line(Component.translatable("questlines.hud.pinned").withStyle(ChatFormatting.BOLD).getVisualOrderText(), accent, 0, null));
            lines.add(new Line(GuiUtil.ellipsize(font, Component.translatable("questlines.hud.preview_quest"), MAX_WIDTH - 4), text, 2, null));
            FormattedCharSequence obj = FormattedCharSequence.composite(
                    GuiUtil.ellipsize(font, Component.translatable("questlines.hud.preview_objective"), MAX_WIDTH - 24),
                    Component.literal(" 2/4").getVisualOrderText());
            lines.add(new Line(obj, text, 6, null));
        } else {
            String headerKey = anyAutoTracked ? "questlines.hud.tracked" : "questlines.hud.pinned";
            lines.add(new Line(Component.translatable(headerKey).withStyle(ChatFormatting.BOLD).getVisualOrderText(), accent, 0, null));
            boolean showObjectives = QuestlinesClientConfig.HUD_SHOW_OBJECTIVES.get();
            int shown = Math.min(QuestlinesClientConfig.HUD_MAX_QUESTS.get(), quests.size());
            for (int i = 0; i < shown; i++) {
                QuestView quest = quests.get(i);
                QuestState state = ClientQuestData.state(quest.id());
                lines.add(new Line(GuiUtil.ellipsize(font, quest.title(), MAX_WIDTH - 10), text, 10, quest));
                if (state == QuestState.COMPLETED) {
                    lines.add(new Line(Component.translatable("questlines.screen.state.completed").getVisualOrderText(), textClaim, 6, null));
                    continue;
                }
                if (!showObjectives) {
                    continue;
                }
                List<ObjectiveView> objectives = quest.objectives();
                for (int j = 0; j < objectives.size(); j++) {
                    ObjectiveView objective = objectives.get(j);
                    boolean unlocked = ClientQuestData.isObjectiveUnlocked(quest, j);
                    int count = Math.min(objective.count(), ClientQuestData.count(quest.id(), objective.id()));
                    boolean done = count >= objective.count();
                    Component progress = Component.literal(" ").append(objective.progress(count));
                    int textWidth = MAX_WIDTH - 6 - font.width(progress);
                    FormattedCharSequence label = GuiUtil.ellipsize(font, objective.text(), textWidth);
                    FormattedCharSequence full = FormattedCharSequence.composite(label, progress.getVisualOrderText());
                    lines.add(new Line(full, done ? textDone : (!unlocked || objective.optional()) ? textDim : text, 6, null, done));
                }
            }
            if (quests.size() > shown) {
                lines.add(new Line(Component.translatable("questlines.hud.more", quests.size() - shown).getVisualOrderText(), textDim, 0, null));
            }
        }

        int width = 0;
        for (Line line : lines) {
            width = Math.max(width, font.width(line.text) + line.indent);
        }
        int height = 0;
        for (int i = 0; i < lines.size(); i++) {
            height += lineHeight(lines, i);
        }
        int innerWidth = Math.max(1, width + PAD * 2);
        int innerHeight = Math.max(1, height + PAD * 2 - 1);
        float scale = textScale();
        return new Layout(lines, Math.max(1, Math.round(innerWidth * scale)), Math.max(1, Math.round(innerHeight * scale)), innerWidth, innerHeight, scale);
    }

    private static void drawBox(GuiGraphicsExtractor graphics, Font font, Layout layout, float opacity, boolean accentLeft) {
        graphics.pose().pushMatrix();
        graphics.pose().scale(layout.scale, layout.scale);
        int boxWidth = layout.innerWidth;
        int boxHeight = layout.innerHeight;
        if (opacity > 0) {
            graphics.fill(0, 0, boxWidth, boxHeight, GuiUtil.withAlpha(Theme.color(ThemeColor.HUD_BACKGROUND) & 0xFFFFFF, opacity));
            graphics.fill(accentLeft ? 0 : boxWidth - 1, 0, accentLeft ? 1 : boxWidth, boxHeight,
                    GuiUtil.withAlpha(Theme.color(ThemeColor.HUD_ACCENT) & 0xFFFFFF, Math.min(1.0F, opacity * 1.8F)));
        }
        int ty = PAD;
        for (int i = 0; i < layout.lines.size(); i++) {
            Line line = layout.lines.get(i);
            if (line.quest != null) {
                ty += 2;
                GuiUtil.item(graphics, GuiUtil.icon(line.quest.icon()), PAD + 4, ty + 3.5F, 0.5F);
            }
            if (line.done) {
                // Done objectives get a check mark, not only a green color.
                graphics.blitSprite(GuiPipeline.TEXTURED, Theme.sprite(ThemeSprite.BADGE_CHECK), PAD, ty + 1, 6, 6);
            }
            graphics.text(font, line.text, PAD + line.indent, ty, line.color, true);
            ty += lineHeight(layout.lines, i) - (line.quest != null ? 2 : 0);
        }
        graphics.pose().popMatrix();
    }

    private static int lineHeight(List<Line> lines, int index) {
        return lines.get(index).quest != null ? 12 : 10;
    }

    /** Moves the tracker below the vanilla status effect icons, which also live in the top right corner. */
    private static int effectOffset(LocalPlayer player) {
        boolean beneficial = false;
        boolean harmful = false;
        for (MobEffectInstance effect : player.getActiveEffects()) {
            if (!effect.showIcon()) {
                continue;
            }
            if (effect.getEffect().value().isBeneficial()) {
                beneficial = true;
            } else {
                harmful = true;
            }
        }
        return harmful ? 52 : beneficial ? 26 : 0;
    }

    private record Layout(List<Line> lines, int boxWidth, int boxHeight, int innerWidth, int innerHeight, float scale) {
    }

    private record Line(FormattedCharSequence text, int color, int indent, @Nullable QuestView quest, boolean done) {

        Line(FormattedCharSequence text, int color, int indent, @Nullable QuestView quest) {
            this(text, color, indent, quest, false);
        }
    }
}
