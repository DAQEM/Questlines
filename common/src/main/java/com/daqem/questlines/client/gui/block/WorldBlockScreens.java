package com.daqem.questlines.client.gui.block;

import com.daqem.questlines.block.QuestBlockEntity;
import com.daqem.questlines.client.gui.QuestlinesScreens;
import com.daqem.questlines.client.gui.book.QuestBookScreen;
import com.daqem.questlines.network.ClientboundBlockScreenPacket;
import net.minecraft.client.Minecraft;

/** Opens the screens a world block asks for. */
public final class WorldBlockScreens {

    private WorldBlockScreens() {
    }

    public static void handle(ClientboundBlockScreenPacket packet) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) {
            return;
        }
        switch (packet.action()) {
            case CONFIGURE -> {
                if (minecraft.level.getBlockEntity(packet.pos()) instanceof QuestBlockEntity block) {
                    minecraft.gui.setScreen(new WorldBlockConfigScreen(block));
                }
            }
            case OPEN_QUESTLINE -> packet.target().ifPresent(line -> {
                QuestBookScreen.rememberQuestline(line);
                QuestlinesScreens.openBook(null);
            });
            case OPEN_QUEST -> packet.target().ifPresent(QuestlinesScreens::openBook);
        }
    }
}
