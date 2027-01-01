package com.daqem.questlines.client.gui.book;

import com.daqem.questlines.client.data.ClientQuestData;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.network.view.QuestlineView;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Which quests the sidebar search lists. Its text field, keys and drawing need a running client; the search itself
 * reads only the client's book, so it runs here without a screen.
 */
class BookSearchTest {

    private final BookSearch search = new BookSearch(null, null, focused -> {
    }, () -> {
    });

    @AfterEach
    void clear() {
        ClientQuestData.clear();
    }

    private static QuestView quest(String path, Identifier line, String title, List<String> tags) {
        return QuestView.builder(BookFixtures.id(path), line, Component.literal(title)).tags(tags).build();
    }

    private static List<String> paths(List<QuestView> quests) {
        return quests.stream().map(quest -> quest.id().getPath()).toList();
    }

    @Test
    void searchesEveryQuestlineInBookOrder() {
        QuestlineView mining = BookFixtures.line("mining", 0);
        QuestlineView smelting = BookFixtures.line("smelting", 1);
        BookFixtures.setBook(List.of(mining, smelting), List.of(
                quest("first_pick", mining.id(), "Iron Pickaxe", List.of()),
                quest("coal", mining.id(), "Coal", List.of()),
                quest("furnace", smelting.id(), "Smelt iron", List.of()),
                quest("ingots", smelting.id(), "Ingots", List.of("iron"))), List.of());

        // Enter opens the first of these, so the order is the book's, whatever the questline.
        assertEquals(List.of("first_pick", "furnace", "ingots"), paths(search.matches("iron")));
        assertEquals(List.of("ingots"), paths(search.matches("#iron")), "A # searches tags only");
        assertEquals(List.of("coal"), paths(search.matches("test:coal")), "Ids are searched too");
        assertTrue(search.matches("diamond").isEmpty());
    }
}
