package com.daqem.questlines.book.parse;

import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStackTemplate;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The Markdown subset used in quest text written as plain strings:
 * <ul>
 *     <li>{@code **bold**}, {@code *italic*} or {@code _italic_}, {@code __underline__}, {@code ~~strikethrough~~}
 *     and {@code `code`} (gray), not nested;</li>
 *     <li>{@code [[quest]]} or {@code [[quest|label]]}: a link to a quest, resolved like a {@code requires} reference,
 *     that opens it in the book;</li>
 *     <li>{@code {item:minecraft:diamond}}: the item's name with an item tooltip, and {@code {key:key.jump}}: the
 *     player's key binding.</li>
 * </ul>
 * A backslash escapes the next character. Text without markers is returned as a literal unchanged.
 */
public final class RichText {

    private static final Pattern TOKEN = Pattern.compile(
            "\\\\(.)"
                    + "|\\*\\*(.+?)\\*\\*"
                    + "|__(.+?)__"
                    + "|~~(.+?)~~"
                    + "|(?<![\\w*])\\*(?!\\s)(.+?)(?<!\\s)\\*(?![\\w*])"
                    + "|(?<!\\w)_(?!\\s)(.+?)(?<!\\s)_(?!\\w)"
                    + "|`(.+?)`"
                    + "|\\[\\[([^\\]|]+)(?:\\|([^\\]]+))?]]"
                    + "|\\{(item|key):([^}\\s]+)}");
    /** Color of quest links. */
    public static final int LINK_COLOR = 0x2F6FB0;

    private RichText() {
    }

    /** Parses one line of quest text. {@code from} resolves relative quest links; null leaves them as written. */
    public static Component parse(String text, @Nullable Identifier from) {
        if (!mayContainMarkup(text)) {
            return Component.literal(text);
        }
        MutableComponent out = Component.empty();
        Matcher matcher = TOKEN.matcher(text);
        int last = 0;
        StringBuilder plain = new StringBuilder();
        while (matcher.find()) {
            plain.append(text, last, matcher.start());
            last = matcher.end();
            if (matcher.group(1) != null) {
                plain.append(matcher.group(1));
                continue;
            }
            flush(out, plain);
            out.append(token(matcher, from));
        }
        plain.append(text.substring(last));
        flush(out, plain);
        return out;
    }

    private static boolean mayContainMarkup(String text) {
        for (int i = 0; i < text.length(); i++) {
            switch (text.charAt(i)) {
                case '*', '_', '~', '`', '[', '{', '\\' -> {
                    return true;
                }
                default -> {
                }
            }
        }
        return false;
    }

    private static void flush(MutableComponent out, StringBuilder plain) {
        if (!plain.isEmpty()) {
            out.append(Component.literal(plain.toString()));
            plain.setLength(0);
        }
    }

    private static Component token(Matcher m, @Nullable Identifier from) {
        if (m.group(2) != null) {
            return Component.literal(m.group(2)).withStyle(ChatFormatting.BOLD);
        }
        if (m.group(3) != null) {
            return Component.literal(m.group(3)).withStyle(ChatFormatting.UNDERLINE);
        }
        if (m.group(4) != null) {
            return Component.literal(m.group(4)).withStyle(ChatFormatting.STRIKETHROUGH);
        }
        if (m.group(5) != null) {
            return Component.literal(m.group(5)).withStyle(ChatFormatting.ITALIC);
        }
        if (m.group(6) != null) {
            return Component.literal(m.group(6)).withStyle(ChatFormatting.ITALIC);
        }
        if (m.group(7) != null) {
            return Component.literal(m.group(7)).withStyle(ChatFormatting.GRAY);
        }
        if (m.group(8) != null) {
            return link(m.group(8).trim(), m.group(9), from);
        }
        String kind = m.group(10);
        String value = m.group(11);
        if (kind.equals("key")) {
            return Component.keybind(value).withStyle(ChatFormatting.BOLD);
        }
        Identifier id = Identifier.tryParse(value);
        Item item = id == null ? null : BuiltInRegistries.ITEM.getOptional(id).orElse(null);
        if (item == null) {
            return Component.literal(m.group());
        }
        // No ItemStack here: books load before item components are bound in some contexts.
        return Component.translatable(item.getDescriptionId())
                .withStyle(Style.EMPTY.withColor(ChatFormatting.DARK_AQUA)
                        .withHoverEvent(new HoverEvent.ShowItem(new ItemStackTemplate(item))));
    }

    private static Component link(String reference, @Nullable String label, @Nullable Identifier from) {
        Identifier target = from == null ? Identifier.tryParse(reference) : BookParser.tryResolveReference(from, reference);
        if (target == null) {
            return Component.literal(label != null ? label : reference);
        }
        Component shown = label != null ? Component.literal(label)
                : Component.translatableWithFallback(ParseContext.langKey("quest", target, "title"), ParseContext.prettify(target.getPath()));
        return Component.empty().append(shown).withStyle(Style.EMPTY.withColor(LINK_COLOR).withUnderlined(true)
                .withClickEvent(new ClickEvent.RunCommand("/questlines open " + target))
                .withHoverEvent(new HoverEvent.ShowText(Component.literal(target.toString()))));
    }

    /**
     * Renders translated multi-line book text like inline text. A description or completion text with a book
     * translation is one translatable component ({@code quest.<ns>.<path>.description}); this replaces it by its
     * translated text split into lines, each parsed as Markdown, so formatting, links and {@code ---} page breaks work
     * in every language. Other lines are kept as they are.
     *
     * @param from   resolves relative quest links, as for {@link #parse}
     * @param lookup the current language's text of a key, or the fallback when the language lacks it
     */
    public static List<Component> expand(List<Component> lines, @Nullable Identifier from, BiFunction<String, String, String> lookup) {
        List<Component> out = null;
        for (int i = 0; i < lines.size(); i++) {
            Component line = lines.get(i);
            if (line.getContents() instanceof TranslatableContents translatable && translatable.getArgs().length == 0
                    && line.getSiblings().isEmpty() && isMultiLineKey(translatable.getKey())) {
                if (out == null) {
                    out = new ArrayList<>(lines.subList(0, i));
                }
                String fallback = translatable.getFallback() != null ? translatable.getFallback() : translatable.getKey();
                String text = lookup.apply(translatable.getKey(), fallback);
                for (String part : text.split("\\R", -1)) {
                    Component parsed = parse(part, from);
                    out.add(line.getStyle().isEmpty() ? parsed : Component.empty().append(parsed).withStyle(line.getStyle()));
                }
            } else if (out != null) {
                out.add(line);
            }
        }
        return out == null ? lines : out;
    }

    /** Whether {@code key} is the derived key of a book description or completion text. */
    public static boolean isMultiLineKey(String key) {
        return (key.startsWith("quest.") || key.startsWith("questline."))
                && (key.endsWith(".description") || key.endsWith(".completion_text"));
    }

    /** Escapes markup characters, so {@link #parse} gives {@code text} back unchanged. */
    public static String escape(String text) {
        if (!mayContainMarkup(text)) {
            return text;
        }
        StringBuilder out = new StringBuilder(text.length() + 8);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '*', '_', '~', '`', '[', '{', '\\' -> out.append('\\');
                default -> {
                }
            }
            out.append(c);
        }
        return out.toString();
    }

    /** Removes markup, for search and narration. */
    public static String plain(String text) {
        return parse(text, null).getString();
    }
}
