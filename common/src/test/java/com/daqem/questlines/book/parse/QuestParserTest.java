package com.daqem.questlines.book.parse;

import com.daqem.questlines.book.ClaimMode;
import com.daqem.questlines.book.ObjectiveOrder;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.QuestShape;
import com.daqem.questlines.book.Visibility;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The fields of a quest file and the questline defaults it falls back to; see {@link QuestParser}. */
class QuestParserTest extends BookParseTestBase {

    @Test
    void questsWithoutObjectivesAreAWarning() {
        file("line/a", "{}");
        QuestBook book = parse();
        assertEquals(1, book.problems().size());
        assertFalse(book.problems().getFirst().error());
    }

    @Test
    void questlineDefaultsApplyUnlessOverridden() {
        file("line/_questline", """
                {"defaults": {"shape": "hexagon", "size": 2.0, "visibility": "unlocked", "claim": "auto", "hide_details_until_unlocked": true}}
                """);
        file("line/a", "{}");
        file("line/b", "{\"shape\": \"square\", \"visibility\": \"requirements_visible\", \"claim\": \"auto_silent\", \"hide_details_until_unlocked\": false, \"size\": 0.5}");
        QuestBook book = parse();
        Quest a = book.quest(id("line/a"));
        assertEquals(QuestShape.HEXAGON, a.shape());
        assertEquals(2.0F, a.size());
        assertEquals(Visibility.UNLOCKED, a.visibility());
        assertEquals(ClaimMode.AUTO, a.claim());
        assertTrue(a.hideDetailsUntilUnlocked());
        Quest b = book.quest(id("line/b"));
        assertEquals(QuestShape.SQUARE, b.shape());
        assertEquals(0.5F, b.size());
        assertEquals(Visibility.REQUIREMENTS_VISIBLE, b.visibility());
        assertEquals(ClaimMode.AUTO_SILENT, b.claim());
        assertFalse(b.hideDetailsUntilUnlocked());
    }

    @Test
    void positionAcceptsArrayAndObject() {
        file("line/a", "{\"position\": [2, -1.5]}");
        file("line/b", "{\"position\": {\"x\": 4, \"y\": 3}}");
        QuestBook book = parse();
        assertEquals(2F, book.quest(id("line/a")).x());
        assertEquals(-1.5F, book.quest(id("line/a")).y());
        assertEquals(4F, book.quest(id("line/b")).x());
        assertEquals(3F, book.quest(id("line/b")).y());
    }

    @Test
    void titleFallsBackToTranslationWithPrettifiedName() {
        file("line/stone_age", "{\"description\": \"one\\ntwo\"}");
        Quest quest = parse().quest(id("line/stone_age"));
        assertEquals("Stone Age", quest.title().getString());
        assertEquals(2, quest.description().size());
        assertEquals("two", quest.description().get(1).getString());
    }

    @Test
    void invalidQuestIsSkippedWithAnError() {
        file("line/a", "{\"visibility\": \"sometimes\"}");
        file("line/b", "{\"requires\": \"a\"}");
        QuestBook book = parse();
        assertEquals(1, book.quests().size());
        // One error for the invalid quest, one for the requirement that now points nowhere.
        assertEquals(2, errors(book).size(), () -> book.problems().toString());
    }

    @Test
    void parsesExclusiveGroupSequentialOrderAndVisibleNever() {
        file("line/_questline", "{\"defaults\": {\"objectives_order\": \"sequential\", \"visible\": \"never\"}}");
        file("line/a", "{\"exclusive_group\": \"choice\", \"objectives\": [{\"type\": \"test:dummy\", \"id\": \"o1\"}, {\"type\": \"test:dummy\", \"id\": \"o2\", \"hidden_until_previous\": true}]}");
        file("line/b", "{\"exclusive_group\": \"choice\", \"objectives_order\": \"any\", \"visible\": \"always\"}");
        QuestBook book = parse();
        assertTrue(errors(book).isEmpty(), () -> book.problems().toString());
        Quest a = book.quest(id("line/a"));
        Quest b = book.quest(id("line/b"));
        assertEquals("choice", a.exclusiveGroup());
        assertEquals(ObjectiveOrder.SEQUENTIAL, a.objectivesOrder());
        assertEquals(Visibility.NEVER, a.visibility());
        assertFalse(a.objectives().get(0).hiddenUntilPrevious());
        assertTrue(a.objectives().get(1).hiddenUntilPrevious());
        assertEquals(ObjectiveOrder.ANY, b.objectivesOrder());
        assertEquals(Visibility.ALWAYS, b.visibility());
        assertEquals(2, book.questsInExclusiveGroup("choice").size());
    }
}
