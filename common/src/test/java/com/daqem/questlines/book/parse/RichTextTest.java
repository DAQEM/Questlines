package com.daqem.questlines.book.parse;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RichTextTest {

    private static final Identifier FROM = Identifier.parse("pack:start/a");

    @Test
    void plainTextIsUnchanged() {
        assertEquals("Mine 10 stone. 2 * 3 = 6", RichText.parse("Mine 10 stone. 2 * 3 = 6", FROM).getString());
        assertEquals("snake_case_name", RichText.parse("snake_case_name", FROM).getString());
    }

    @Test
    void inlineStyles() {
        Component text = RichText.parse("a **b** *c* __d__ ~~e~~ `f` _g_", FROM);
        assertEquals("a b c d e f g", text.getString());
        assertTrue(text.getSiblings().get(1).getStyle().isBold());
        assertTrue(text.getSiblings().get(3).getStyle().isItalic());
        assertTrue(text.getSiblings().get(5).getStyle().isUnderlined());
        assertTrue(text.getSiblings().get(7).getStyle().isStrikethrough());
        assertEquals(TextColor.fromLegacyFormat(ChatFormatting.GRAY), text.getSiblings().get(9).getStyle().getColor());
    }

    @Test
    void escapes() {
        assertEquals("**not bold**", RichText.parse("\\*\\*not bold\\*\\*", FROM).getString());
    }

    @Test
    void questLinksResolveLikeRequirements() {
        Component text = RichText.parse("See [[stone_age|the stone age]] and [[other:x/y]].", FROM);
        Component link = text.getSiblings().get(1);
        assertEquals("the stone age", link.getString());
        ClickEvent click = link.getStyle().getClickEvent();
        assertEquals(new ClickEvent.RunCommand("/questlines open pack:start/stone_age"), click);
        assertEquals(new ClickEvent.RunCommand("/questlines open other:x/y"), text.getSiblings().get(3).getStyle().getClickEvent());
    }

    @Test
    void itemsAndKeys() {
        Component text = RichText.parse("Get {item:minecraft:diamond} and press {key:key.jump}. {item:nope:nothing}", FROM);
        assertNotNull(text.getSiblings().get(1).getStyle().getHoverEvent(), text.getSiblings().toString());
        assertTrue(text.getString().endsWith("{item:nope:nothing}"));
    }

    @Test
    void escapeRoundTripsThroughParse() {
        String text = "2 * 3 = 6, snake_case, [[not a link]], {item:x} and a \\ backslash";
        assertEquals(text, RichText.parse(RichText.escape(text), FROM).getString());
        assertEquals("plain", RichText.escape("plain"));
    }

    @Test
    void expandsOnlyTranslatedDescriptionsAndKeepsTheirStyle() {
        Component other = Component.translatable("item.minecraft.stone");
        Component literal = Component.literal("**not parsed again**");
        Component description = Component.translatableWithFallback("quest.pack.start.a.description", "x")
                .withStyle(ChatFormatting.GRAY);
        List<Component> lines = List.of(literal, description, other);
        List<Component> out = RichText.expand(lines, FROM, (key, fallback) -> "*One*\r\nTwo");

        assertEquals(List.of("**not parsed again**", "One", "Two", other.getString()), out.stream().map(Component::getString).toList());
        assertEquals(TextColor.fromLegacyFormat(ChatFormatting.GRAY), out.get(1).getStyle().getColor());
        assertTrue(out.get(1).getSiblings().getFirst().getSiblings().getFirst().getStyle().isItalic(), out.get(1)::toString);
        List<Component> untouched = List.of(literal, other);
        assertSame(untouched, RichText.expand(untouched, FROM, (key, fallback) -> "unused"));
        assertTrue(RichText.isMultiLineKey("questline.pack.start.completion_text"));
        assertFalse(RichText.isMultiLineKey("quest.pack.start.a.title"));
    }
}
