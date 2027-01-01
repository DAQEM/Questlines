package com.daqem.questlines.book.parse;

import com.daqem.questlines.book.Appearance;
import com.daqem.questlines.book.QuestDefaults;
import com.daqem.questlines.book.Questline;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.GsonHelper;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Reads a {@code _questline} file: title, description, icon, order, category, focus quest, the defaults for its
 * quests and its appearance. Questlines without a file get an implicit one.
 */
final class QuestlineParser {

    private QuestlineParser() {
    }

    /** {@code context} names the questline; {@code baseDefaults} are the defaults of its book. */
    static Questline parse(ParseContext context, JsonObject source, QuestDefaults baseDefaults) {
        Identifier id = context.quest();
        JsonObject json = Definitions.check(context, Definitions.Kind.LINE, "line", source);
        Component title = context.translatableText(json, "title", ParseContext.langKey("questline", id, "title"));
        if (title == null) {
            title = Component.translatableWithFallback(ParseContext.langKey("questline", id, "title"), ParseContext.prettify(id.getPath()));
        }
        checkDecorations(context, json);
        QuestDefaults defaults = json.has("defaults")
                ? FieldException.at("defaults", () -> QuestDefaultsParser.parse(context.at("defaults"),
                        GsonHelper.getAsJsonObject(json, "defaults"), baseDefaults))
                : baseDefaults;
        Identifier category = parseCategory(id, json);
        Identifier focus = parseFocus(id, json);
        Appearance appearance = AppearanceParser.parse(id, json, false);
        return new Questline(id, title, context.translatableLines(json, "description", ParseContext.langKey("questline", id, "description")),
                context.optionalIcon(json, "icon"),
                GsonHelper.getAsInt(json, "order", 0), category, focus, defaults, appearance);
    }

    /** A questline that has quests but no {@code _questline} file. */
    static Questline implicit(Identifier id, QuestDefaults defaults) {
        return new Questline(id, Component.translatableWithFallback(ParseContext.langKey("questline", id, "title"),
                ParseContext.prettify(id.getPath())), List.of(), null, 1000, null, null, defaults);
    }

    /** Decorations are drawn by the editor; the book only checks them against their definitions. */
    private static void checkDecorations(ParseContext context, JsonObject json) {
        if (!json.has("decorations")) {
            return;
        }
        JsonArray decorations = json.getAsJsonArray("decorations");
        for (int i = 0; i < decorations.size(); i++) {
            JsonElement element = decorations.get(i);
            int index = i;
            FieldException.run("decorations[" + i + "]", () -> {
                JsonObject decoration = element.getAsJsonObject();
                Definitions.check(context.at("decorations[" + index + "]"), Definitions.Kind.DECORATION,
                        GsonHelper.getAsString(decoration, "type"), decoration);
            });
        }
    }

    private static @Nullable Identifier parseCategory(Identifier id, JsonObject json) {
        if (!json.has("category")) {
            return null;
        }
        String rawCategory = GsonHelper.getAsString(json, "category").trim();
        return rawCategory.isEmpty() ? null : BookParser.resolveQuestlineReference(id, rawCategory);
    }

    /** The quest the book centres on when the questline opens; resolved like a reference from a quest in the folder. */
    private static @Nullable Identifier parseFocus(Identifier id, JsonObject json) {
        if (!json.has("focus")) {
            return null;
        }
        String rawFocus = GsonHelper.getAsString(json, "focus").trim();
        if (rawFocus.isEmpty()) {
            return null;
        }
        Identifier sentinel = Identifier.fromNamespaceAndPath(id.getNamespace(), id.getPath() + "/" + BookParser.QUESTLINE_FILE);
        return BookParser.resolveReference(sentinel, rawFocus);
    }
}
