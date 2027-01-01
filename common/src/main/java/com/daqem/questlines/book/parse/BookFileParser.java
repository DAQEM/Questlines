package com.daqem.questlines.book.parse;

import com.daqem.questlines.book.Appearance;
import com.daqem.questlines.book.BookProblem;
import com.daqem.questlines.book.Category;
import com.daqem.questlines.book.QuestDefaults;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DynamicOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.GsonHelper;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Reads the {@code book} files: the book title and appearance, its categories, and the quest defaults of each
 * namespace. Every pack may have a book file; a later file overrides the title and appearance of an earlier one.
 */
final class BookFileParser {

    private final DynamicOps<JsonElement> ops;
    private final Predicate<String> translated;
    private final List<BookProblem> problems;

    private @Nullable Component title;
    private Appearance appearance = Appearance.NONE;
    private final Map<Identifier, Category> categories = new LinkedHashMap<>();
    private final Map<String, QuestDefaults> defaultsByNamespace = new HashMap<>();

    BookFileParser(DynamicOps<JsonElement> ops, Predicate<String> translated, List<BookProblem> problems) {
        this.ops = ops;
        this.translated = translated;
        this.problems = problems;
    }

    /** Reads one book file; an invalid file is reported, keeping whatever was read before the error. */
    void read(Identifier id, JsonObject json) {
        try {
            ParseContext context = new ParseContext(ops, id, Map.of(), translated,
                    (field, message) -> problems.add(new BookProblem(id, false, message, field)));
            Component parsedTitle = context.translatableText(json, "title", ParseContext.langKey("book", id, "title"));
            if (parsedTitle != null) {
                title = parsedTitle;
            }
            Appearance parsedAppearance = AppearanceParser.parse(id, json, true);
            if (!parsedAppearance.equals(Appearance.NONE)) {
                appearance = parsedAppearance;
            }
            if (json.has("defaults")) {
                defaultsByNamespace.put(id.getNamespace(),
                        QuestDefaultsParser.parse(context.at("defaults"), GsonHelper.getAsJsonObject(json, "defaults"), QuestDefaults.DEFAULT));
            }
            if (json.has("categories")) {
                JsonArray array = GsonHelper.getAsJsonArray(json, "categories");
                for (int i = 0; i < array.size(); i++) {
                    Category category = parseCategory(context, id.getNamespace(),
                            GsonHelper.convertToJsonObject(array.get(i), "category"), i);
                    categories.put(category.id(), category);
                }
            }
        } catch (RuntimeException e) {
            problems.add(new BookProblem(id, true, "Invalid book file: " + e.getMessage(), FieldException.fieldOf(e)));
        }
    }

    @Nullable Component title() {
        return title;
    }

    Appearance appearance() {
        return appearance;
    }

    /** Categories by id, in file order; validation adds the categories questlines name but no book file declares. */
    Map<Identifier, Category> categories() {
        return categories;
    }

    /** The quest defaults the book file of {@code namespace} sets, or the built-in ones. */
    QuestDefaults defaults(String namespace) {
        return defaultsByNamespace.getOrDefault(namespace, QuestDefaults.DEFAULT);
    }

    private static Category parseCategory(ParseContext context, String namespace, JsonObject json, int defaultOrder) {
        String rawId = GsonHelper.getAsString(json, "id");
        Identifier id = rawId.contains(":") ? Identifier.parse(rawId) : Identifier.fromNamespaceAndPath(namespace, rawId);
        Component title = context.translatableText(json, "title", ParseContext.langKey("category", id, "title"));
        if (title == null) {
            title = Component.translatableWithFallback(ParseContext.langKey("category", id, "title"),
                    ParseContext.prettify(id.getPath()));
        }
        int order = GsonHelper.getAsInt(json, "order", defaultOrder);
        boolean collapsed = GsonHelper.getAsBoolean(json, "collapsed", false);
        return new Category(id, title, order, collapsed);
    }
}
