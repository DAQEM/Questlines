package com.daqem.questlines.book.files;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonParseException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BookFormatTest {

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    @Test
    void readsYamlAndJsonIntoTheSameTree() {
        JsonObject fromYaml = BookFormat.read("a.yaml", """
                title: Stone Age
                position: [1, 2.5]
                requires: welcome
                objectives:
                  - type: break_block
                    block: minecraft:stone
                    count: 10
                """);
        assertEquals(json("""
                {"title":"Stone Age","position":[1,2.5],"requires":"welcome",
                 "objectives":[{"type":"break_block","block":"minecraft:stone","count":10}]}
                """), fromYaml);
        assertEquals(fromYaml, BookFormat.read("a.json", fromYaml.toString()));
    }

    @Test
    void yamlErrorsNameTheFile() {
        JsonParseException error = assertThrows(JsonParseException.class, () -> BookFormat.read("pack/a.yaml", "title: [unclosed"));
        assertTrue(error.getMessage().contains("pack/a.yaml"), error.getMessage());
        assertThrows(JsonParseException.class, () -> BookFormat.read("a.yml", "- a\n- b\n"));
    }

    @Test
    void yamlEditsKeepCommentsAndUnchangedFields() {
        String before = """
                # The first quest
                title: Welcome # shown in the book
                position: [0, 0]
                # Rewards stay as written
                rewards:
                  - type: xp
                    amount: 10
                obsolete: true
                """;
        JsonObject edited = BookFormat.read("a.yaml", before);
        edited.add("position", JsonParser.parseString("[3, 4]"));
        edited.remove("obsolete");
        edited.addProperty("shape", "diamond");
        String after = BookFormat.write("a.yaml", before, edited);
        assertTrue(after.contains("# The first quest"), after);
        assertTrue(after.contains("# shown in the book"), after);
        assertTrue(after.contains("# Rewards stay as written"), after);
        assertFalse(after.contains("obsolete"), after);
        assertEquals(edited, BookFormat.read("a.yaml", after));
    }
}
