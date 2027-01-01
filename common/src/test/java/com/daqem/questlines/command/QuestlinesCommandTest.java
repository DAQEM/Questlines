package com.daqem.questlines.command;

import com.daqem.questlines.api.QuestlinesPermissions;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.tree.CommandNode;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.daqem.questlines.support.TestQuests.book;
import static com.daqem.questlines.support.TestQuests.id;
import static com.daqem.questlines.support.TestQuests.quest;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuestlinesCommandTest {

    private final QuestBook previous = QuestBook.get();

    @AfterEach
    void restoreBook() {
        QuestBook.set(previous);
    }

    @Test
    void assemblesTheSubcommandsInOrder() {
        CommandTrees trees = CommandTrees.full();
        List<String> children = trees.node().getChildren().stream().map(CommandNode::getName).toList();
        assertEquals(List.of("edit", "block", "reload", "backup", "import", "export", "open", "share", "hud", "problems",
                "validate", "rewards", "debug", "party", "stage", "lock", "admin", "progress", "playtest", "stats"), children);
    }

    @Test
    void everySubcommandOfTheFullTreeIsReachable() {
        List<String> usage = CommandTrees.full().usage();
        for (String command : List.of("questlines edit", "questlines reload", "questlines open <quest>", "questlines hud",
                "questlines backup restore <id>", "questlines export docs", "questlines problems", "questlines validate",
                "questlines rewards <targets> grant <quest>", "questlines debug trace <player> <quest> <seconds>",
                "questlines party leave preview", "questlines stage server add <stage>", "questlines lock <targets> status",
                "questlines admin team <key> <quest>", "questlines progress <targets> set <target> <objective> <value>")) {
            assertTrue(usage.contains(command), command);
        }
        assertEquals(73, usage.size());
    }

    @Test
    void theSmallScreenOpenersHaveTheirPermissions() {
        CommandTrees trees = CommandTrees.full();
        trees.assertRequires(QuestlinesPermissions.OPEN, "edit");
        trees.assertRequires(QuestlinesPermissions.OPEN, "open");
        trees.assertRequires(QuestlinesPermissions.OPEN, "hud");
        trees.assertRequires(QuestlinesPermissions.RELOAD, "reload");
        trees.assertRuns("questlines open");
        trees.assertRuns("questlines open pack:line/quest");
        trees.assertRejected("questlines open Not An Id");
        trees.assertRejected("questlines hud now");
    }

    @Test
    void packmakerCommandsHangOffTheSameRoot() {
        CommandTrees trees = CommandTrees.full();
        List<String> usage = trees.usage();
        assertTrue(usage.containsAll(List.of("questlines playtest start", "questlines playtest start fresh",
                "questlines playtest stop", "questlines playtest status", "questlines stats", "questlines stats <quest>")));
        assertTrue(usage.contains("questlines progress <targets> complete all"), "The main tree is kept");
        trees.assertRequires(QuestlinesPermissions.PLAYTEST, "playtest");
        trees.assertRequires(QuestlinesPermissions.STATS, "stats");
        trees.assertRuns("questlines stats pack:line/quest");
        trees.assertRejected("questlines playtest start empty");
    }

    @Test
    void textsUseTheCommandKeyWithAnEnglishFallback() {
        Component text = QuestlinesCommand.text("rewards_granted", "Granted rewards of %s to %s player(s)", "a:b", 2);
        TranslatableContents contents = (TranslatableContents) text.getContents();
        assertEquals("questlines.command.rewards_granted", contents.getKey());
        assertEquals("Granted rewards of a:b to 2 player(s)", text.getString());
    }

    @Test
    void requireQuestFindsBookQuestsAndRejectsOthers() throws CommandSyntaxException {
        Quest known = quest("known").build();
        QuestBook.set(book(known));
        assertSame(known, QuestlinesCommand.requireQuest(id("known")));

        CommandSyntaxException error = assertThrows(CommandSyntaxException.class, () -> QuestlinesCommand.requireQuest(id("missing")));
        assertEquals("Unknown quest: test:missing", error.getRawMessage().getString());
        assertEquals(error.getRawMessage().getString(), QuestlinesCommand.unknownQuest(id("missing")).getRawMessage().getString());
    }
}
