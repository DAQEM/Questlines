package com.daqem.questlines.client.gui;

import com.daqem.questlines.client.config.QuestlinesClientConfig;
import com.daqem.questlines.client.data.ClientAdminView;
import com.daqem.questlines.client.data.ClientQuestData;
import com.daqem.questlines.client.data.QuestlineCompletion;
import com.daqem.questlines.client.gui.book.QuestBookScreen;
import com.daqem.questlines.client.gui.hud.QuestlinesHudEditor;
import com.daqem.questlines.client.gui.toast.QuestToast;
import com.daqem.questlines.network.ClientboundNotifyPacket;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.network.view.QuestlineView;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Entry points from networking and key bindings into the client UI.
 */
public final class QuestlinesScreens {

    private QuestlinesScreens() {
    }

    private static final QuestlineCompletion COMPLETION = new QuestlineCompletion();

    /** Celebrates questlines that just became complete: a card in the middle of the screen and an optional chat line. */
    private static void checkQuestlines() {
        // Another player's book in the admin view is not the local player's progress.
        if (ClientAdminView.active()) {
            return;
        }
        Map<Identifier, Boolean> completion = new HashMap<>();
        for (QuestlineView line : ClientQuestData.questlines()) {
            completion.put(line.id(), line.completed());
        }
        for (Identifier id : COMPLETION.update(completion)) {
            QuestlineView line = ClientQuestData.questline(id);
            if (line == null) {
                continue;
            }
            if (QuestlinesClientConfig.QUESTLINE_COMPLETE_CARD.get()) {
                QuestlineCompleteCard.show(line);
            }
            List<QuestView> quests = ClientQuestData.questsIn(id);
            if (QuestlinesClientConfig.COMPLETED_CHAT.get() && !quests.isEmpty()) {
                // The open command takes a quest; the questline's focus quest (or its first) opens the questline.
                Identifier target = line.focus().orElse(quests.getFirst().id());
                Component title = ComponentUtils.wrapInSquareBrackets(line.title()).withStyle(style -> style
                        .withColor(ChatFormatting.GOLD)
                        .withClickEvent(new ClickEvent.RunCommand("/questlines open " + target))
                        .withHoverEvent(new HoverEvent.ShowText(Component.translatable("questlines.chat.open_questline"))));
                chat(Component.translatable("questlines.chat.questline_completed", title).withStyle(ChatFormatting.GREEN));
            }
        }
    }

    /** Chat line for a completed quest; clicking the title opens it in the book. */
    private static void questCompletedChat(Identifier questId, Component title) {
        Component link = ComponentUtils.wrapInSquareBrackets(title).withStyle(style -> style
                .withColor(ChatFormatting.GOLD)
                .withClickEvent(new ClickEvent.RunCommand("/questlines open " + questId))
                .withHoverEvent(new HoverEvent.ShowText(Component.translatable("questlines.chat.open_quest"))));
        chat(Component.translatable("questlines.chat.quest_completed", link).withStyle(ChatFormatting.GRAY));
    }

    private static void chat(Component message) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null) {
            minecraft.gui.hud.getChat().addClientSystemMessage(message);
        }
    }

    /** Subscribes the progress feedback and the questline-complete celebration to quest data changes. */
    public static void init() {
        ClientQuestData.addProgressListener(QuestlinesScreens::showProgressFeedback);
        ClientQuestData.addListener(QuestlinesScreens::checkQuestlines);
    }

    /** Shows aggregated objective progress updates above the hotbar when enabled. */
    private static void showProgressFeedback(List<ClientQuestData.ProgressDelta> deltas) {
        if (deltas.isEmpty() || !QuestlinesClientConfig.PROGRESS_ACTIONBAR.get()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.gui.screen() instanceof QuestBookScreen) {
            return;
        }
        ClientQuestData.ProgressDelta first = deltas.getLast();
        Component message;
        if (deltas.size() == 1) {
            message = Component.empty()
                    .append(first.quest().title().copy().withStyle(ChatFormatting.GOLD))
                    .append(Component.literal(": ").withStyle(ChatFormatting.GRAY))
                    .append(first.objective().text().copy().withStyle(ChatFormatting.WHITE))
                    .append(Component.literal(" (").append(first.objective().progress(first.newCount())).append(")")
                            .withStyle(first.newCount() >= first.objective().count() ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
        } else {
            message = Component.empty()
                    .append(first.quest().title().copy().withStyle(ChatFormatting.GOLD))
                    .append(Component.literal(": ").withStyle(ChatFormatting.GRAY))
                    .append(first.objective().text().copy().withStyle(ChatFormatting.WHITE))
                    .append(Component.literal(" (").append(first.objective().progress(first.newCount())).append(") ").withStyle(ChatFormatting.YELLOW))
                    .append(Component.translatable("questlines.hud.more", deltas.size() - 1).withStyle(ChatFormatting.GRAY));
        }
        minecraft.gui.hud.setOverlayMessage(message, false);
    }

    /** Opens the quest book, or focuses {@code quest} in it when it is already open. */
    public static void openBook(@Nullable Identifier quest) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            return;
        }
        if (minecraft.gui.screen() instanceof QuestBookScreen screen) {
            if (quest != null) {
                screen.focus(quest);
            }
            return;
        }
        minecraft.gui.setScreen(new QuestBookScreen(quest));
    }

    /** Opens UILib's shared HUD editor for the pinned quests tracker. */
    public static void openHudEditor() {
        QuestlinesHudEditor.open();
    }

    private static long lastClaimSound;

    public static void notify(ClientboundNotifyPacket packet) {
        Minecraft minecraft = Minecraft.getInstance();
        switch (packet.kind()) {
            case COMPLETED -> {
                if (QuestlinesClientConfig.COMPLETED_TOAST.get()) {
                    QuestToast.show(minecraft.gui.toastManager(), packet.kind(), packet.title(), packet.icon(), packet.header());
                }
                if (QuestlinesClientConfig.COMPLETED_CHAT.get()) {
                    questCompletedChat(packet.quest(), packet.title());
                }
            }
            case UNLOCKED -> {
                if (QuestlinesClientConfig.UNLOCKED_TOAST.get()) {
                    QuestToast.show(minecraft.gui.toastManager(), packet.kind(), packet.title(), packet.icon(), packet.header());
                }
            }
            case CUSTOM -> QuestToast.show(minecraft.gui.toastManager(), packet.kind(), packet.title(), packet.icon(), packet.header());
            case CLAIMED -> {
                if (!QuestlinesClientConfig.CLAIM_SOUND.get()) {
                    return;
                }
                // "Claim all" sends one notification per quest; play the sound once.
                long now = System.currentTimeMillis();
                if (now - lastClaimSound > 250) {
                    lastClaimSound = now;
                    minecraft.getSoundManager().play(SimpleSoundInstance.forUI(Holder.direct(SoundEvents.PLAYER_LEVELUP), 1.2F, 0.6F));
                }
            }
        }
    }
}
