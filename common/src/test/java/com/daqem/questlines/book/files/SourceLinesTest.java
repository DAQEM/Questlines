package com.daqem.questlines.book.files;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SourceLinesTest {

    @Test
    void findsJsonFieldLines() {
        SourceLines lines = SourceLines.of("a.json", """
                {
                  "title": "A \\"quoted\\" title",
                  "requires": ["x",
                    "y"],
                  "objectives": [
                    {
                      "type": "have_item",
                      "item": "minecraft:stone"
                    }
                  ]
                }
                """);
        assertEquals(2, lines.line("title"));
        assertEquals(3, lines.line("requires[0]"));
        assertEquals(4, lines.line("requires[1]"));
        assertEquals(8, lines.line("objectives[0].item"));
        // Missing fields fall back to the closest parent.
        assertEquals(6, lines.line("objectives[0].count"));
        assertEquals(0, lines.line("rewards"));
    }

    @Test
    void findsYamlFieldLinesFromYamlConfigMarks() {
        SourceLines lines = SourceLines.of("a.yaml", """
                title: Stone Age
                # a comment
                objectives:
                  - type: break_block
                    block: minecraft:stone
                  - type: have_item
                    item: minecraft:dirt
                    count: 4
                """);
        assertEquals(1, lines.line("title"));
        assertTrue(lines.has("objectives[1].count"));
        assertEquals(8, lines.line("objectives[1].count"));
        assertEquals(5, lines.line("objectives[0].block"));
    }

    @Test
    void brokenFilesGiveWhatWasFound() {
        SourceLines lines = SourceLines.of("a.json", "{\n \"title\": \"x\",\n \"count\": ");
        assertEquals(2, lines.line("title"));
    }
}
