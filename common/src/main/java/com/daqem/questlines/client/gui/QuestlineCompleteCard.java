package com.daqem.questlines.client.gui;

import com.daqem.questlines.client.gui.theme.ThemeColor;
import com.daqem.questlines.client.gui.theme.ThemeDefinition;
import com.daqem.questlines.client.gui.theme.ThemeManager;
import com.daqem.questlines.client.gui.theme.ThemeSprite;

import com.daqem.questlines.client.data.ClientQuestData;
import com.daqem.questlines.client.data.QuestlineCompletion;
import com.daqem.questlines.client.gui.book.QuestBookScreen;
import com.daqem.questlines.network.view.QuestlineView;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.ARGB;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * The big "questline complete" card in the middle of the screen. Drawn as a HUD layer in game and by the quest book
 * itself while it is open; it fades out by itself and a click in the book dismisses it.
 */
public final class QuestlineCompleteCard {

    private static final long DURATION = 6000L;
    private static final long FADE_IN = 300L;
    private static final long FADE_OUT = 700L;
    private static final int WIDTH = 210;
    private static final int HEIGHT = 92;

    private static final Deque<QuestlineView> QUEUE = new ArrayDeque<>();
    private static @Nullable QuestlineView current;
    private static long shownAt;

    private QuestlineCompleteCard() {
    }

    public static void show(QuestlineView line) {
        QUEUE.add(line);
        if (current == null) {
            next();
        }
    }

    /** The questline on the card right now, or null. */
    public static @Nullable QuestlineView current() {
        return current;
    }

    public static void dismiss() {
        current = null;
        next();
    }

    public static void clear() {
        QUEUE.clear();
        current = null;
    }

    private static void next() {
        current = QUEUE.poll();
        shownAt = Util.getMillis();
        if (current != null) {
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0F, 1.0F));
        }
    }

    /** HUD layer entry point; the book draws the card itself so it is not blurred behind it. */
    public static void renderHud(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.gui.hud.isHidden() || minecraft.gui.screen() instanceof QuestBookScreen) {
            return;
        }
        render(graphics, minecraft.font, false);
    }

    /** Draws the card centered on the screen when one is showing. */
    public static void render(GuiGraphicsExtractor graphics, Font font, boolean inBook) {
        if (current == null) {
            return;
        }
        ThemeDefinition previous = Theme.enter(
                ThemeManager.forQuestline(current.id()));
        try {
            renderCard(graphics, font, inBook);
        } finally {
            Theme.restore(previous);
        }
    }

    private static void renderCard(GuiGraphicsExtractor graphics, Font font, boolean inBook) {
        if (current == null) {
            return;
        }
        long age = Util.getMillis() - shownAt;
        if (age > DURATION) {
            dismiss();
            if (current == null) {
                return;
            }
            age = 0;
        }
        float alpha = Math.min(1.0F, age / (float) FADE_IN);
        if (age > DURATION - FADE_OUT) {
            alpha = Math.min(alpha, (DURATION - age) / (float) FADE_OUT);
        }
        alpha = Math.clamp(alpha, 0.0F, 1.0F);
        int screenW = graphics.guiWidth();
        int screenH = graphics.guiHeight();
        graphics.nextStratum();
        graphics.fill(0, 0, screenW, screenH, ARGB.color(Math.round(alpha * 110), 0x000000));

        int x0 = (screenW - WIDTH) / 2;
        int y0 = (screenH - HEIGHT) / 2 - 10;
        int slide = Math.round((1.0F - alpha) * 8);
        y0 += slide;
        int white = ARGB.white(alpha);
        graphics.blitSprite(GuiPipeline.TEXTURED, Theme.sprite(ThemeSprite.FRAME), x0, y0, WIDTH, HEIGHT, white);
        graphics.blitSprite(GuiPipeline.TEXTURED, Theme.sprite(ThemeSprite.PAPER), x0 + 6, y0 + 6, WIDTH - 12, HEIGHT - 12, white);

        QuestlineView line = current;
        int cx = x0 + WIDTH / 2;
        float pulse = 0.55F + 0.25F * (float) Math.sin(age / 260.0);
        graphics.blitSprite(GuiPipeline.TEXTURED, Theme.sprite(ThemeSprite.GLOW), cx - 22, y0 + 4, 44, 44, GuiUtil.withAlpha(Theme.color(ThemeColor.GOLD), pulse * alpha));
        if (alpha > 0.4F) {
            GuiUtil.item(graphics, GuiUtil.icon(ClientQuestData.questlineIcon(line)), cx, y0 + 26, 1.5F);
        }

        int fade = Math.max(4, Math.round(alpha * 255));
        Component header = Component.translatable("questlines.card.questline_complete").withStyle(ChatFormatting.BOLD);
        centered(graphics, font, header.getVisualOrderText(), cx, y0 + 46, ARGB.color(fade, Theme.color(ThemeColor.GOLD_DARK)));
        centered(graphics, font, GuiUtil.ellipsize(font, line.title(), WIDTH - 24), cx, y0 + 58, ARGB.color(fade, Theme.color(ThemeColor.TEXT_DARK)));
        // "All N quests done" counts only the quests the questline needs: optional ones are left out, and a questline
        // of only optional quests (complete after any one of them) gets no count at all.
        int required = QuestlineCompletion.requiredQuests(ClientQuestData.questsIn(line.id()), ClientQuestData::state);
        Component detail = inBook
                ? Component.translatable("questlines.card.dismiss")
                : required > 0 ? Component.translatable("questlines.card.quests_done", required) : null;
        if (detail != null) {
            centered(graphics, font, detail.getVisualOrderText(), cx, y0 + 72, ARGB.color(fade, Theme.color(ThemeColor.TEXT_MUTED)));
        }
    }

    /** Text centered on {@code cx}, without the drop shadow that {@code centeredText} adds: the card is paper, like the book. */
    private static void centered(GuiGraphicsExtractor graphics, Font font, FormattedCharSequence text, int cx, int y, int color) {
        graphics.text(font, text, cx - font.width(text) / 2, y, color, false);
    }
}
