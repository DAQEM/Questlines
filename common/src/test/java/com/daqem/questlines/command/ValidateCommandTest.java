package com.daqem.questlines.command;

import com.daqem.questlines.book.BookProblem;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.TextColor;
import org.junit.jupiter.api.Test;

import static com.daqem.questlines.support.TestQuests.id;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** {@link ValidateCommand#problemLine}: how one book problem shows in chat. */
class ValidateCommandTest {

    @Test
    void anErrorWithFileLineAndField() {
        BookProblem problem = new BookProblem(id("q"), true, "Unknown item", "objectives[0].item").located("quests/q.json", 12);
        Component line = ValidateCommand.problemLine(problem);
        assertEquals("✖ test:q (quests/q.json:12, objectives[0].item): Unknown item", line.getString());
        assertEquals(TextColor.fromLegacyFormat(ChatFormatting.RED), line.getStyle().getColor());
        assertEquals(new ClickEvent.CopyToClipboard("quests/q.json:12"), line.getStyle().getClickEvent());
        assertEquals(new HoverEvent.ShowText(Component.literal("quests/q.json:12")), line.getStyle().getHoverEvent());
    }

    @Test
    void aWarningWithoutALocationCopiesTheQuestId() {
        Component line = ValidateCommand.problemLine(new BookProblem(id("q"), false, "Never unlocks"));
        assertEquals("⚠ test:q: Never unlocks", line.getString());
        assertEquals(TextColor.fromLegacyFormat(ChatFormatting.YELLOW), line.getStyle().getColor());
        assertEquals(new ClickEvent.CopyToClipboard("test:q"), line.getStyle().getClickEvent());
    }

    @Test
    void aFieldWithoutAFile() {
        Component line = ValidateCommand.problemLine(new BookProblem(id("q"), true, "Must be positive", "count"));
        assertEquals("✖ test:q (count): Must be positive", line.getString());
    }
}
