package com.daqem.questlines.importer.ftb;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FtbTextTest {

    @Test
    void stylesBecomeMarkdown() {
        assertEquals("Find a **tree** now", FtbText.text("Find a &ltree&r now").getAsString());
        assertEquals("*leaning* and __under__ and ~~gone~~", FtbText.text("&oleaning&r and &nunder&r and &mgone").getAsString());
        assertEquals("plain **bold** ", FtbText.text("plain &lbold &r").getAsString());
        assertEquals("100 & more", FtbText.text("100 & more").getAsString());
        assertEquals("a &l literal", FtbText.text("a \\&l literal").getAsString());
    }

    @Test
    void markdownCharactersAreEscaped() {
        assertEquals("2 \\* 3 and snake_case and \\_x\\_ and \\[[q]] and \\{item:x}",
                FtbText.text("2 * 3 and snake_case and _x_ and [[q]] and {item:x}").getAsString());
    }

    @Test
    void colorsAndCombinedStylesBecomeComponents() {
        JsonElement text = FtbText.text("&aGreen&r and &l&oboth");
        assertTrue(text.isJsonObject());
        JsonObject root = text.getAsJsonObject();
        var extra = root.getAsJsonArray("extra");
        assertEquals("Green", extra.get(0).getAsJsonObject().get("text").getAsString());
        assertEquals("green", extra.get(0).getAsJsonObject().get("color").getAsString());
        JsonObject both = extra.get(extra.size() - 1).getAsJsonObject();
        assertTrue(both.get("bold").getAsBoolean());
        assertTrue(both.get("italic").getAsBoolean());
        assertTrue(FtbText.text("&ksecret").isJsonObject());
    }

    @Test
    void specialLines() {
        assertEquals(FtbText.PAGE_BREAK, FtbText.line("{@pagebreak}").text().getAsString());
        FtbText.Line image = FtbText.line("{image:minecraft:textures/a.png width:10}");
        assertNull(image.text());
        assertNotNull(image.dropped());
        assertTrue(FtbText.line("{\"text\":\"json\",\"color\":\"red\"}").text().isJsonObject());
        assertTrue(FtbText.line("[\"a\",{\"text\":\"b\"}]").text().isJsonArray());
        assertEquals("not \\{item:json", FtbText.line("not {item:json").text().getAsString());
    }

    @Test
    void plainAndLegacy() {
        assertEquals("Green bold", FtbText.plain("&aGreen &lbold"));
        assertEquals("§aGreen §lbold & co", FtbText.legacy("&aGreen &lbold & co"));
        assertEquals("keep &a", FtbText.legacy("keep \\&a"));
    }
}
