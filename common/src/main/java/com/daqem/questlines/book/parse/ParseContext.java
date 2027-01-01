package com.daqem.questlines.book.parse;

import com.daqem.questlines.api.EditableType;
import com.daqem.questlines.book.reward.RewardTable;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DynamicOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.Identifier;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.item.ItemStackTemplate;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

/**
 * Shared helpers for parsing book JSON. Holds registry-aware ops so item components and text resolve correctly.
 *
 * @param ops          registry-aware JSON ops
 * @param quest        the quest (or table/questline) being parsed, used for generated ids and lang keys
 * @param rewardTables reward tables loaded so far, indexed by table id
 * @param translated   keys the book's lang files translate; text with such a derived key becomes translatable
 * @param warnings     receives problems that do not stop the document from loading, as {@code (field, message)}
 */
public record ParseContext(DynamicOps<JsonElement> ops, Identifier quest, Map<Identifier, RewardTable> rewardTables,
                           Predicate<String> translated, BiConsumer<String, String> warnings) {

    public ParseContext(DynamicOps<JsonElement> ops, Identifier quest) {
        this(ops, quest, Map.of());
    }

    public ParseContext(DynamicOps<JsonElement> ops, Identifier quest, Map<Identifier, RewardTable> rewardTables) {
        this(ops, quest, rewardTables, key -> false);
    }

    /** A context that drops warnings. */
    public ParseContext(DynamicOps<JsonElement> ops, Identifier quest, Map<Identifier, RewardTable> rewardTables,
                        Predicate<String> translated) {
        this(ops, quest, rewardTables, translated, (field, message) -> {
        });
    }

    /** Reports a problem with {@code field} that does not stop the document from loading. */
    public void warn(String field, String message) {
        warnings.accept(field, message);
    }

    /** This context for a part of the document, such as {@code objectives[2]}: its warnings name fields below it. */
    public ParseContext at(String field) {
        return new ParseContext(ops, quest, rewardTables, translated,
                (child, message) -> warnings.accept(FieldException.join(field, child), message));
    }

    /**
     * The document with every field it sets under another name copied to the field's own name, see
     * {@link EditableType#canonical}; a deprecated name is reported as a warning.
     */
    public JsonObject canonical(EditableType type, JsonObject json) {
        return type.canonical(json, (old, field) -> warn(old, "'" + old + "' is deprecated, use '" + field + "'"));
    }

    /**
     * The document of a {@code typeName} as its parser reads it: {@link #canonical}, then checked against the types
     * of its fields.
     */
    public JsonObject read(EditableType type, JsonObject json, String typeName) {
        return type.validate(canonical(type, json))
                .getOrThrow(message -> new JsonParseException("Invalid '" + typeName + "': " + message));
    }

    /**
     * Inline text, or the book translation of {@code key} with the inline text as its fallback when a book lang file
     * has the key.
     */
    public @Nullable Component translatableText(JsonObject json, String field, String key) {
        Component inline = optionalText(json, field);
        if (inline == null || !translated.test(key)) {
            return inline;
        }
        return Component.translatableWithFallback(key, inline.getString());
    }

    /**
     * Like {@link #translatableText}, for multi-line fields. A translation is one component whose text is Markdown
     * with line breaks and {@code ---} page breaks; the quest book renders it like inline lines (see
     * {@link RichText#expand}). The fallback is the inline source, so it renders the same way.
     */
    public List<Component> translatableLines(JsonObject json, String field, String key) {
        List<Component> lines = lines(json, field);
        if (lines.isEmpty() || !translated.test(key)) {
            return lines;
        }
        return List.of(Component.translatableWithFallback(key, source(json.get(field), lines)));
    }

    /**
     * The Markdown source of a multi-line field: a string as written, or string lines joined with line breaks. Lines
     * written as JSON text components are kept as their escaped plain text.
     */
    private static String source(JsonElement element, List<Component> parsed) {
        List<String> lines = new ArrayList<>();
        if (element.isJsonPrimitive()) {
            return element.getAsString();
        }
        if (element.isJsonArray() && element.getAsJsonArray().asList().stream().allMatch(JsonElement::isJsonPrimitive)) {
            element.getAsJsonArray().forEach(line -> lines.add(line.getAsString()));
        } else {
            parsed.forEach(line -> lines.add(RichText.escape(line.getString())));
        }
        return String.join("\n", lines);
    }

    public RewardTable rewardTable(String reference) {
        Identifier id = reference.contains(":")
                ? Identifier.parse(reference)
                : Identifier.fromNamespaceAndPath(quest.getNamespace(), reference);
        RewardTable table = rewardTables.get(id);
        if (table == null) {
            throw new JsonParseException("Unknown reward table '" + id + "'");
        }
        return table;
    }

    public <T> T decode(Codec<T> codec, JsonElement json, String field) {
        return codec.parse(ops, json).getOrThrow(message -> new JsonParseException("Invalid '" + field + "': " + message));
    }

    /** A string is read as {@link RichText} Markdown; an object or array is read as a JSON text component. */
    public Component text(JsonElement json, String field) {
        if (json.isJsonPrimitive()) {
            return RichText.parse(json.getAsString(), quest);
        }
        return decode(ComponentSerialization.CODEC, json, field);
    }

    public @Nullable Component optionalText(JsonObject json, String field) {
        return json.has(field) ? text(json.get(field), field) : null;
    }

    /** A string is split into lines on line breaks; an array gives one line per element. */
    public List<Component> lines(JsonObject json, String field) {
        List<Component> lines = new ArrayList<>();
        if (!json.has(field)) {
            return lines;
        }
        JsonElement element = json.get(field);
        if (element.isJsonArray()) {
            for (JsonElement line : element.getAsJsonArray()) {
                lines.add(text(line, field));
            }
        } else if (element.isJsonPrimitive()) {
            for (String line : element.getAsString().split("\n", -1)) {
                lines.add(RichText.parse(line, quest));
            }
        } else {
            lines.add(text(element, field));
        }
        return lines;
    }

    public @Nullable ItemStackTemplate optionalIcon(JsonObject json, String field) {
        return json.has(field) ? decode(ItemStackTemplate.CODEC, json.get(field), field) : null;
    }

    public static String getString(JsonObject json, String field, String fallback) {
        return GsonHelper.getAsString(json, field, fallback);
    }

    /** {@code getting_started/stone_age} becomes {@code Stone Age}. */
    public static String prettify(String path) {
        String last = path.substring(path.lastIndexOf('/') + 1);
        StringBuilder builder = new StringBuilder();
        for (String word : last.split("[_\\-]")) {
            if (word.isEmpty()) {
                continue;
            }
            if (!builder.isEmpty()) {
                builder.append(' ');
            }
            builder.append(word.substring(0, 1).toUpperCase(Locale.ROOT)).append(word.substring(1));
        }
        return builder.toString();
    }

    /** {@code quest.mypack.getting_started.stone_age.title} style key. */
    public static String langKey(String kind, Identifier id, String suffix) {
        return kind + "." + id.getNamespace() + "." + id.getPath().replace('/', '.') + "." + suffix;
    }
}
