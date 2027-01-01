package com.daqem.questlines.client.lang;

import com.daqem.questlines.book.parse.RichText;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Translated description and completion texts as the quest book shows them. The book's translations reach the client
 * language through Knot's server translations ({@code questlines:book}); a translated text is one Markdown string,
 * which this splits into lines and renders like text written in the quest file.
 */
public final class TranslatedLines {

    /** Expanded lines by the synced list they came from, for the language they were expanded in. */
    private static final Map<List<Component>, List<Component>> EXPANDED = new IdentityHashMap<>();
    private static @Nullable Language expandedIn;

    private TranslatedLines() {
    }

    /**
     * Description or completion text lines as the quest book shows them: a translated text is split into lines and
     * rendered as Markdown with {@code ---} page breaks (see {@link RichText#expand}). Cached per synced list and
     * language.
     */
    public static List<Component> expand(List<Component> lines, @Nullable Identifier from) {
        if (lines.isEmpty()) {
            return lines;
        }
        Language language = Language.getInstance();
        if (language != expandedIn || EXPANDED.size() > 256) {
            EXPANDED.clear();
            expandedIn = language;
        }
        return EXPANDED.computeIfAbsent(lines, ignored -> RichText.expand(lines, from, language::getOrDefault));
    }
}
