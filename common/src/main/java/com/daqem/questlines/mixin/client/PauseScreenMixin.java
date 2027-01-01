package com.daqem.questlines.mixin.client;

import com.daqem.questlines.client.gui.PauseMenuButton;
import net.minecraft.client.gui.layouts.LayoutElement;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.PauseScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/**
 * Adds the Quests button to the pause menu's row of small icon buttons. The row is the only {@link LinearLayout}
 * handed to the grid's row helper, and it is caught just before it is added, while it can still grow; vanilla then
 * arranges and centres it. Runs on every {@code init()}, so resizing the window keeps the button.
 */
@Mixin(PauseScreen.class)
public abstract class PauseScreenMixin {

    @ModifyArg(
            method = "createPauseMenu",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/layouts/GridLayout$RowHelper;addChild(Lnet/minecraft/client/gui/layouts/LayoutElement;ILnet/minecraft/client/gui/layouts/LayoutSettings;)Lnet/minecraft/client/gui/layouts/LayoutElement;"),
            index = 0
    )
    private LayoutElement questlines$addQuestsButton(LayoutElement child) {
        if (child instanceof LinearLayout iconRow) {
            PauseMenuButton.addTo(iconRow);
        }
        return child;
    }
}
