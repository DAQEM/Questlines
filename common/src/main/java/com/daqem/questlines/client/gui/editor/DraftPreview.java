package com.daqem.questlines.client.gui.editor;

import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.QuestShape;
import com.daqem.questlines.book.Requirement;
import com.daqem.questlines.book.objective.Objective;
import com.daqem.questlines.book.parse.BookParser;
import com.daqem.questlines.book.parse.ParseContext;
import com.daqem.questlines.book.reward.Reward;
import com.daqem.questlines.editor.DraftOps;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.network.view.RequirementView;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStackTemplate;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Client-side previews of draft documents. Canvas nodes are built tolerantly, so a quest that does not parse yet still
 * shows where it is. Full validation stays on the server.
 */
final class DraftPreview {

    /** A parsed objective or reward line for the inspector. */
    record Line(Component text, Optional<ItemStackTemplate> icon) {
    }

    private DraftPreview() {
    }

    private static @Nullable DynamicOps<JsonElement> ops() {
        var player = Minecraft.getInstance().player;
        return player == null ? null : player.registryAccess().createSerializationContext(JsonOps.INSTANCE);
    }

    /** Node views for every quest of a questline in the draft. */
    static List<QuestView> views(JsonObject files, Identifier questline) {
        DynamicOps<JsonElement> ops = ops();
        List<QuestView> views = new ArrayList<>();
        for (Identifier id : DraftOps.questsIn(files, questline)) {
            JsonObject doc = DraftOps.document(files, id);
            if (doc != null) {
                views.add(view(ops, id, doc));
            }
        }
        return views;
    }

    /** The canvas node of a draft quest. A value that is invalid while being typed keeps its default. */
    static QuestView view(@Nullable DynamicOps<JsonElement> ops, Identifier id, JsonObject doc) {
        List<RequirementView> edges = new ArrayList<>();
        for (JsonElement ref : DraftOps.requires(doc)) {
            Requirement r = BookParser.tryParseRequirement(id, ref, Requirement.State.COMPLETED);
            if (r != null) {
                // Drafts show no player state, so every edge reads as met.
                edges.add(new RequirementView(r.kind(), r.target(), r.objective() == null ? "" : r.objective(), r.state(),
                        Component.empty(), true));
            }
        }
        Component title = Component.literal(ParseContext.prettify(id.getPath().substring(id.getPath().lastIndexOf('/') + 1)));
        Optional<ItemStackTemplate> icon = Optional.empty();
        if (ops != null) {
            ParseContext ctx = new ParseContext(ops, id);
            if (doc.has("title")) {
                title = parsedOr(() -> ctx.text(doc.get("title"), "title"), title);
            }
            icon = parsedOr(() -> Optional.ofNullable(ctx.optionalIcon(doc, "icon")), icon);
        }
        float[] p = DraftOps.position(doc);
        return QuestView.builder(id, BookParser.questlineIdOf(id), title).icon(icon).position(p[0], p[1])
                .size(size(doc.get("size"))).shape(shape(doc.get("shape"))).requires(edges).build();
    }

    /** {@code parse}, or {@code fallback} when the value does not parse yet. */
    private static <T> T parsedOr(Supplier<T> parse, T fallback) {
        try {
            return parse.get();
        } catch (JsonParseException e) {
            return fallback;
        }
    }

    private static float size(@Nullable JsonElement size) {
        return size != null && size.isJsonPrimitive() && size.getAsJsonPrimitive().isNumber()
                ? Math.clamp(size.getAsFloat(), 0.25F, 4F) : 1;
    }

    private static QuestShape shape(@Nullable JsonElement shape) {
        if (shape != null && shape.isJsonPrimitive()) {
            for (QuestShape value : QuestShape.values()) {
                if (value.name().equalsIgnoreCase(shape.getAsString())) {
                    return value;
                }
            }
        }
        return QuestShape.CIRCLE;
    }

    private static final Map<String, Map<String, List<Line>>> PARSED = new LinkedHashMap<>(16, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Map<String, List<Line>>> eldest) {
            return size() > 32;
        }
    };

    /**
     * Objective and reward lines as players would see them ("objectives", "rewards"), or an empty map when the quest
     * does not parse. Requirements are ignored so a quest can be previewed on its own.
     */
    static Map<String, List<Line>> lines(JsonObject files, Identifier id) {
        JsonObject doc = DraftOps.document(files, id);
        DynamicOps<JsonElement> ops = ops();
        if (doc == null || ops == null) {
            return Map.of();
        }
        String key = id + "\n" + doc;
        return PARSED.computeIfAbsent(key, k -> parse(ops, files, id, doc));
    }

    private static Map<String, List<Line>> parse(DynamicOps<JsonElement> ops, JsonObject files, Identifier id, JsonObject doc) {
        Map<Identifier, JsonObject> documents = new HashMap<>();
        for (String key : files.keySet()) {
            Identifier other = Identifier.tryParse(key);
            if (other != null && other.getPath().startsWith(BookParser.REWARD_TABLES_PREFIX)) {
                documents.put(other, files.getAsJsonObject(key));
            }
        }
        JsonObject alone = doc.deepCopy();
        alone.remove("requires");
        alone.remove("exclusive_group");
        documents.put(id, alone);
        // The parser reports an invalid quest as a problem and leaves it out of the book.
        QuestBook book = new BookParser(ops).parse(documents);
        Quest quest = book.quest(id);
        if (quest == null) {
            return Map.of();
        }
        List<Line> objectives = new ArrayList<>();
        for (Objective objective : quest.objectives()) {
            objectives.add(new Line(objective.displayText(), Optional.ofNullable(objective.displayIcon())));
        }
        List<Line> rewards = new ArrayList<>();
        for (Reward reward : quest.rewards()) {
            rewards.add(new Line(reward.displayText(), Optional.ofNullable(reward.displayIcon())));
        }
        return Map.of("objectives", objectives, "rewards", rewards);
    }
}
