package com.daqem.questlines.client.gui.book;

import com.daqem.knot.Knot;
import com.daqem.questlines.client.data.ClientAdminView;
import com.daqem.questlines.client.gui.Theme;
import com.daqem.questlines.client.gui.theme.ThemeColor;
import com.daqem.questlines.network.ClientboundAdminViewPacket;
import com.daqem.questlines.network.ServerboundAcceptPacket;
import com.daqem.questlines.network.ServerboundAdminPacket;
import com.daqem.questlines.network.ServerboundClaimPacket;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.progress.QuestState;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.Optional;
import java.util.function.Consumer;

/**
 * The action row at the bottom of the quest detail panel: accept, claim (once every choice reward has a pick) or
 * claimed; in the admin view, complete, reset and lock for the viewed player instead.
 */
final class DetailFooter {

    /** Height of the row, rule included. */
    static final int HEIGHT = 24;

    private final BookUi ui;
    private final DetailRewards rewards;
    private final Consumer<Component> onTooltip;

    /** @param onTooltip receives the explanation of an admin button that cannot be used now */
    DetailFooter(BookUi ui, DetailRewards rewards, Consumer<Component> onTooltip) {
        this.ui = ui;
        this.rewards = rewards;
        this.onTooltip = onTooltip;
    }

    /** Whether the quest has an action to show in the footer: always in the admin view. */
    static boolean shows(QuestView quest, QuestState state) {
        return ClientAdminView.active() || state == QuestState.AVAILABLE || (!quest.autoClaim() && state.isDone());
    }

    /** Draws the row from {@code top} down; the buttons span the frame's column and the rule above them 4 px more each side. */
    void render(QuestDetailPanel.Frame f, int top) {
        GuiGraphicsExtractor graphics = f.graphics();
        graphics.fill(f.left() - 4, top, f.left() + f.width() + 4, top + 1, Theme.color(ThemeColor.PAPER_LINE));
        int buttonY = top + 5;
        ClientboundAdminViewPacket.State admin = ClientAdminView.state();
        if (admin != null) {
            renderAdmin(f, admin, buttonY);
            return;
        }
        Identifier questId = f.quest().id();
        if (f.state() == QuestState.AVAILABLE) {
            ui.button(graphics, f.left(), buttonY, f.width(), 15, Component.translatable("questlines.screen.accept"), BookUi.Style.GOLD, true,
                    () -> Knot.NETWORKING.sendToServer(new ServerboundAcceptPacket(questId)));
        } else if (f.state() == QuestState.COMPLETED) {
            boolean ready = rewards.allChoicesPicked(f.quest());
            Component label = Component.translatable(ready ? "questlines.screen.claim" : "questlines.screen.choose_reward");
            ui.button(graphics, f.left(), buttonY, f.width(), 15, label, BookUi.Style.GOLD, ready,
                    () -> Knot.NETWORKING.sendToServer(new ServerboundClaimPacket(Optional.of(questId), rewards.choices())));
        } else {
            ui.button(graphics, f.left(), buttonY, f.width(), 15, Component.translatable("questlines.screen.claimed"), BookUi.Style.GOLD, false, () -> {
            });
        }
    }

    /** Complete, reset and lock buttons of the admin view; they need the viewed player online. */
    private void renderAdmin(QuestDetailPanel.Frame f, ClientboundAdminViewPacket.State admin, int y) {
        GuiGraphicsExtractor graphics = f.graphics();
        Identifier questId = f.quest().id();
        int left = f.left();
        int width = f.width();
        int gap = 3;
        int each = (width - gap * 2) / 3;
        boolean online = admin.online();
        boolean done = f.state().isDone();
        boolean locked = admin.isLocked(questId);
        boolean questLocked = admin.locked().contains(questId);
        boolean hovered = ui.button(graphics, left, y, each, 15, Component.translatable("questlines.admin.complete"), BookUi.Style.GOLD,
                online && !done, () -> ClientAdminView.act(ServerboundAdminPacket.Action.COMPLETE, questId));
        hovered |= ui.button(graphics, left + each + gap, y, each, 15, Component.translatable("questlines.admin.reset"), BookUi.Style.SLATE,
                online, () -> ClientAdminView.act(ServerboundAdminPacket.Action.RESET, questId));
        Component lockLabel = Component.translatable(questLocked ? "questlines.admin.unlock" : "questlines.admin.lock");
        hovered |= ui.button(graphics, left + (each + gap) * 2, y, width - (each + gap) * 2, 15, lockLabel,
                locked ? BookUi.Style.GOLD : BookUi.Style.SLATE, online, () -> ClientAdminView.act(ServerboundAdminPacket.Action.LOCK, questId));
        if (hovered && !online) {
            onTooltip.accept(Component.translatable("questlines.admin.offline_tooltip"));
        } else if (hovered && locked) {
            onTooltip.accept(Component.translatable("questlines.admin.locked_tooltip"));
        }
    }
}
