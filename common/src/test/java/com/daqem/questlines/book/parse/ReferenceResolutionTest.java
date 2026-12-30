package com.daqem.questlines.book.parse;

import com.daqem.questlines.book.Requirement;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class ReferenceResolutionTest {

    private static final Identifier FROM = Identifier.fromNamespaceAndPath("pack", "getting_started/stone_age");

    @Test
    void absoluteReferenceIsUsedAsIs() {
        assertEquals(Identifier.fromNamespaceAndPath("other", "combat/first_blood"),
                BookParser.resolveReference(FROM, "other:combat/first_blood"));
    }

    @Test
    void pathReferenceIsRelativeToNamespace() {
        assertEquals(Identifier.fromNamespaceAndPath("pack", "combat/first_blood"),
                BookParser.resolveReference(FROM, "combat/first_blood"));
    }

    @Test
    void bareNameIsASibling() {
        assertEquals(Identifier.fromNamespaceAndPath("pack", "getting_started/gather_wood"),
                BookParser.resolveReference(FROM, "gather_wood"));
    }

    @Test
    void bareNameAtRootStaysAtRoot() {
        Identifier root = Identifier.fromNamespaceAndPath("pack", "intro");
        assertEquals(Identifier.fromNamespaceAndPath("pack", "other"), BookParser.resolveReference(root, "other"));
    }

    @Test
    void bareNameInNestedFolderIsASibling() {
        Identifier nested = Identifier.fromNamespaceAndPath("pack", "a/b/c");
        assertEquals(Identifier.fromNamespaceAndPath("pack", "a/b/d"), BookParser.resolveReference(nested, "d"));
    }

    @Test
    void questlineIsTheFolder() {
        assertEquals(Identifier.fromNamespaceAndPath("pack", "getting_started"), BookParser.questlineIdOf(FROM));
        assertEquals(Identifier.fromNamespaceAndPath("pack", "a/b"),
                BookParser.questlineIdOf(Identifier.fromNamespaceAndPath("pack", "a/b/c")));
    }

    @Test
    void rootFilesBelongToMainQuestline() {
        assertEquals(Identifier.fromNamespaceAndPath("pack", "main"),
                BookParser.questlineIdOf(Identifier.fromNamespaceAndPath("pack", "intro")));
    }

    @Test
    void tryResolveReferenceReturnsNullForInvalidIds() {
        assertEquals(Identifier.fromNamespaceAndPath("pack", "getting_started/gather_wood"),
                BookParser.tryResolveReference(FROM, "gather_wood"));
        assertNull(BookParser.tryResolveReference(FROM, "Not An Id"));
        assertNull(BookParser.tryResolveReference(FROM, "pack:UPPER"));
    }

    @Test
    void tryParseRequirementReturnsNullForRequirementsThatDoNotParse() {
        Requirement quest = BookParser.tryParseRequirement(FROM, new JsonPrimitive("gather_wood"), Requirement.State.COMPLETED);
        assertNotNull(quest);
        assertEquals(Identifier.fromNamespaceAndPath("pack", "getting_started/gather_wood"), quest.target());
        for (String invalid : List.of("\"\"", "\"@\"", "\"a#\"", "\"Bad Id\"", "[]", "{}",
                "{\"quest\": \"a\", \"state\": \"nope\"}", "{\"objective\": \"no_hash\"}")) {
            assertNull(BookParser.tryParseRequirement(FROM, JsonParser.parseString(invalid), Requirement.State.COMPLETED), invalid);
        }
    }
}
