package com.daqem.questlines.client.gui.book;

import com.daqem.knot.Knot;
import com.daqem.questlines.client.BookKeys;
import com.daqem.questlines.client.data.ClientAdminView;
import com.daqem.questlines.client.data.ClientQuestData;
import com.daqem.questlines.client.gui.Theme;
import com.daqem.questlines.client.gui.theme.ThemeColor;
import com.daqem.questlines.client.gui.theme.ThemeSprite;
import com.daqem.questlines.network.ServerboundPinPacket;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.progress.QuestState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.function.Consumer;

/**
 * The small buttons in the top right corner of the quest detail panel, right to left: close, pin, share, and the
 * history arrows. They stay put while the content scrolls.
 */
final class DetailHeaderButtons {

    /** One history arrow: its glyph, tooltip, whether there is history that way, and what it does. */
    private record Arrow(String glyph, Component label, boolean enabled, Runnable action) {
    }

    private final BookUi ui;
    private final Runnable close;
    private final QuestDetailPanel.History history;
    private final Consumer<Component> onTooltip;

    /** @param onTooltip receives the tooltip of a hovered button */
    DetailHeaderButtons(BookUi ui, Runnable close, QuestDetailPanel.History history, Consumer<Component> onTooltip) {
        this.ui = ui;
        this.close = close;
        this.history = history;
        this.onTooltip = onTooltip;
    }

    /** Draws the buttons along the top edge, {@code right} being the panel's right edge. */
    void render(GuiGraphicsExtractor graphics, QuestView quest, QuestState state, int right, int top) {
        int y = top + 4;
        // Each button is 9 px wide with 3 px between them.
        ui.closeButton(graphics, right - 13, y, close);
        if (!ClientAdminView.active()) {
            renderPinToggle(graphics, quest, state, right - 25, y);
        }
        renderShareButton(graphics, quest, right - 37, y);
        renderHistoryButtons(graphics, right - 63, y);
    }

    /** Small icon toggle that pins/unpins the quest on the HUD tracker (also dismisses auto-tracked quests). */
    private void renderPinToggle(GuiGraphicsExtractor graphics, QuestView quest, QuestState state, int x, int y) {
        boolean pinned = ClientQuestData.isPinned(quest.id());
        boolean autoTracked = !pinned && ClientQuestData.isAutoTracked(quest.id());
        boolean tracked = pinned || autoTracked;
        if (state == QuestState.LOCKED || state == QuestState.EXCLUDED || state == QuestState.CLAIMED && !tracked) {
            return;
        }
        String pinKey = pinned ? "questlines.screen.unpin" : autoTracked ? "questlines.screen.unpin_auto" : "questlines.screen.pin";
        boolean hovered = ui.clickable(graphics, x, y, x + 9, y + 9, Component.translatable(pinKey), () -> togglePin(quest.id(), pinned, autoTracked));
        if (hovered) {
            onTooltip.accept(Component.translatable(pinKey));
        }
        Identifier sprite = tracked
                ? (hovered ? Theme.sprite(ThemeSprite.PIN_ACTIVE_HOVERED) : Theme.sprite(ThemeSprite.PIN_ACTIVE))
                : (hovered ? Theme.sprite(ThemeSprite.PIN_HOVERED) : Theme.sprite(ThemeSprite.PIN));
        graphics.blitSprite(GuiPipeline.TEXTURED, sprite, x, y, 9, 9);
    }

    private static void togglePin(Identifier questId, boolean pinned, boolean autoTracked) {
        if (pinned) {
            ClientQuestData.dismissAutoTrack(questId);
            Knot.NETWORKING.sendToServer(new ServerboundPinPacket(questId, false));
        } else if (autoTracked) {
            ClientQuestData.dismissAutoTrack(questId);
        } else {
            ClientQuestData.allowAutoTrack(questId);
            Knot.NETWORKING.sendToServer(new ServerboundPinPacket(questId, true));
        }
    }

    /** Posts the quest to chat as a link that opens it for other players (through {@code /questlines share}). */
    private void renderShareButton(GuiGraphicsExtractor graphics, QuestView quest, int x, int y) {
        boolean hovered = ui.clickable(graphics, x, y, x + 9, y + 9, Component.translatable("questlines.screen.share"), () -> share(quest.id()));
        if (hovered) {
            onTooltip.accept(Component.translatable("questlines.screen.share"));
        }
        graphics.blitSprite(GuiPipeline.TEXTURED, hovered ? Theme.sprite(ThemeSprite.SHARE_HOVERED) : Theme.sprite(ThemeSprite.SHARE), x, y, 9, 9);
    }

    static void share(Identifier questId) {
        var player = Minecraft.getInstance().player;
        if (player != null) {
            player.connection.sendCommand("questlines share " + questId);
        }
    }

    /** Back and forward arrows through the quests opened before; hidden when there is no history either way. */
    private void renderHistoryButtons(GuiGraphicsExtractor graphics, int x, int y) {
        boolean backEnabled = history.canGoBack().getAsBoolean();
        boolean forwardEnabled = history.canGoForward().getAsBoolean();
        if (!backEnabled && !forwardEnabled) {
            return;
        }
        renderArrow(graphics, x, y, new Arrow("◂",
                Component.translatable("questlines.screen.history_back", BookKeys.HISTORY_BACK.label()), backEnabled, history.goBack()));
        renderArrow(graphics, x + 12, y, new Arrow("▸",
                Component.translatable("questlines.screen.history_forward", BookKeys.HISTORY_FORWARD.label()), forwardEnabled, history.goForward()));
    }

    private void renderArrow(GuiGraphicsExtractor graphics, int x, int y, Arrow arrow) {
        boolean hovered = arrow.enabled() && ui.clickable(graphics, x, y, x + 10, y + 9, arrow.label(), arrow.action());
        int color = !arrow.enabled() ? Theme.color(ThemeColor.TEXT_DISABLED)
                : hovered ? Theme.color(ThemeColor.GOLD) : Theme.color(ThemeColor.TEXT_DARK);
        graphics.centeredText(ui.font, arrow.glyph(), x + 5, y + 1, color);
        if (hovered) {
            onTooltip.accept(arrow.label());
        }
    }
}
