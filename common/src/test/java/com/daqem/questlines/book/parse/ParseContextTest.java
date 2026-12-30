package com.daqem.questlines.book.parse;

import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ParseContextTest {

    @Test
    void prettifyUsesLastPathSegment() {
        assertEquals("Stone Age", ParseContext.prettify("getting_started/stone_age"));
    }

    @Test
    void prettifySplitsOnUnderscoresAndDashes() {
        assertEquals("Iron Age Two", ParseContext.prettify("iron-age_two"));
    }

    @Test
    void prettifySkipsEmptyWords() {
        assertEquals("A B", ParseContext.prettify("__a__b_"));
    }

    @Test
    void prettifySingleWord() {
        assertEquals("Main", ParseContext.prettify("main"));
    }

    @Test
    void langKeyReplacesSlashesWithDots() {
        assertEquals("quest.mypack.getting_started.stone_age.title",
                ParseContext.langKey("quest", Identifier.fromNamespaceAndPath("mypack", "getting_started/stone_age"), "title"));
    }

    @Test
    void langKeyForQuestline() {
        assertEquals("questline.mypack.combat.title",
                ParseContext.langKey("questline", Identifier.fromNamespaceAndPath("mypack", "combat"), "title"));
    }
}
