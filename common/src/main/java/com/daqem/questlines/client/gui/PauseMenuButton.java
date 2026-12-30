package com.daqem.questlines.client.gui;

import com.daqem.questlines.Questlines;
import com.daqem.questlines.client.config.QuestlinesClientConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.SpriteIconButton;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * The Quests icon button in the pause menu's row of small buttons (friends, other players, bugs, feedback).
 */
public final class PauseMenuButton {

    private static final Identifier SPRITE = Questlines.API.getId("pause_menu/quests");
    private static final Component LABEL = Component.translatable("questlines.pause_menu.quests");

    private PauseMenuButton() {
    }

    /** Appends the button to the icon row before the pause screen lays it out, so vanilla centres it with the rest. */
    public static void addTo(LinearLayout iconRow) {
        if (!QuestlinesClientConfig.PAUSE_MENU_BUTTON.get() || Minecraft.getInstance().player == null) {
            return;
        }
        boolean[] present = {false};
        iconRow.visitWidgets(widget -> present[0] |= isQuestsButton(widget));
        if (present[0]) {
            return;
        }
        iconRow.addChild(SpriteIconButton.builder(LABEL, button -> QuestlinesScreens.openBook(null), true)
                .width(20)
                .sprite(SPRITE, 16, 16)
                .withTootip()
                .build());
    }

    private static boolean isQuestsButton(AbstractWidget widget) {
        return widget instanceof SpriteIconButton && widget.getMessage().equals(LABEL);
    }
}
