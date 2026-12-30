package com.daqem.questlines.command;

import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.Waypoint;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.Test;

import static com.daqem.questlines.support.TestQuests.quest;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** {@link ShareCommand#shareMessage}: what everyone sees when a player shares a quest. */
class ShareCommandTest {

    @Test
    void linksTheQuestSoClickingOpensIt() {
        Quest quest = quest("gather").build();
        Component message = ShareCommand.shareMessage(Component.literal("Alex"), quest);
        assertEquals("Alex shared a quest: [gather]", message.getString());

        TranslatableContents contents = (TranslatableContents) message.getContents();
        assertEquals("questlines.command.shared", contents.getKey());
        Component link = (Component) contents.getArgs()[1];
        assertEquals(new ClickEvent.RunCommand("/questlines open test:gather"), link.getStyle().getClickEvent());
    }

    @Test
    void addsTheFirstWaypointAsCopyableCoordinates() {
        Quest quest = quest("fortress").waypoint(new Waypoint(100, 70, -250, null, null)).build();
        Component message = ShareCommand.shareMessage(Component.literal("Alex"), quest);
        assertEquals("Alex shared a quest: [fortress] at [100 70 -250]", message.getString());

        Component location = message.getSiblings().getLast();
        Component coordinates = (Component) ((TranslatableContents) location.getContents()).getArgs()[0];
        assertEquals(new ClickEvent.CopyToClipboard("100 70 -250"), coordinates.getStyle().getClickEvent());
    }
}
