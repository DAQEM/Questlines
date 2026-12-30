package com.daqem.questlines.client.gui.hud;

import com.daqem.questlines.client.config.HudAnchor;
import com.daqem.questlines.client.config.QuestlinesClientConfig;
import com.daqem.uilib.gui.hud.HudEditorScreen;
import com.daqem.uilib.gui.hud.HudElement;
import com.daqem.uilib.gui.hud.HudPlacement;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Bridges Questlines' client HUD config with UILib's shared {@link HudEditorScreen}.
 */
public final class QuestlinesHudEditor {

    private QuestlinesHudEditor() {
    }

    /** Converts the current client config values into a UILib {@link HudPlacement}. */
    public static HudPlacement currentPlacement() {
        HudAnchor anchor = QuestlinesClientConfig.HUD_ANCHOR.get();
        float scale = (float) Math.clamp(QuestlinesClientConfig.HUD_SCALE.get(), 0.25, 4.0);
        float opacity = (float) Math.clamp(QuestlinesClientConfig.HUD_BACKGROUND_OPACITY.get(), 0.0, 1.0);
        return new HudPlacement(
                anchor.horizontal(),
                anchor.vertical(),
                QuestlinesClientConfig.HUD_X_OFFSET.get(),
                QuestlinesClientConfig.HUD_Y_OFFSET.get(),
                scale,
                opacity,
                QuestlinesClientConfig.HUD_ENABLED.get());
    }

    /** Persists a {@link HudPlacement} back into {@link QuestlinesClientConfig}. */
    public static void savePlacement(HudPlacement placement) {
        QuestlinesClientConfig.HUD_ANCHOR.set(HudAnchor.from(placement.horizontal(), placement.vertical()));
        QuestlinesClientConfig.HUD_X_OFFSET.set(Math.clamp(placement.offsetX(), -2000, 2000));
        QuestlinesClientConfig.HUD_Y_OFFSET.set(Math.clamp(placement.offsetY(), -2000, 2000));
        QuestlinesClientConfig.HUD_SCALE.set(Math.clamp((double) placement.scale(), 0.25, 4.0));
        QuestlinesClientConfig.HUD_BACKGROUND_OPACITY.set(Math.clamp((double) placement.opacity(), 0.0, 1.0));
        QuestlinesClientConfig.HUD_ENABLED.set(placement.visible());
        QuestlinesClientConfig.CONFIG.save();
    }

    /** Opens UILib's shared HUD editor for the pinned/tracked quests overlay. */
    public static void open() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null) {
            return;
        }
        HudElement element = PinnedQuestsHud.editorElement(minecraft.font, currentPlacement(), QuestlinesHudEditor::savePlacement);
        minecraft.gui.setScreen(new HudEditorScreen(Component.translatable("questlines.hud.editor_title"), List.of(element)));
    }
}
