package com.daqem.questlines.book.parse;

import com.daqem.questlines.book.reward.RewardTable;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.entity.EntityType;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Reads the {@code reward_tables/<name>} files: their weighted entries, the optional crate look and the mob drops
 * of the table's crate, and the order to read them in so every table comes after the tables it references.
 */
final class RewardTableParser {

    private RewardTableParser() {
    }

    /**
     * Reward table ids in an order where every table comes after the tables it references, file order otherwise.
     * A reference is any string {@code table} field inside the table that names another table file. Tables that
     * reference each other in a loop keep file order and are added to {@code cyclic}.
     */
    static List<Identifier> tableOrder(Map<Identifier, JsonObject> files, Set<Identifier> cyclic) {
        Map<Identifier, Set<Identifier>> references = new LinkedHashMap<>();
        files.forEach((id, json) -> {
            Set<Identifier> refs = new LinkedHashSet<>();
            collectTableReferences(json, id.getNamespace(), files.keySet(), refs);
            references.put(id, refs);
        });
        List<Identifier> order = new ArrayList<>();
        Set<Identifier> done = new HashSet<>();
        Set<Identifier> visiting = new LinkedHashSet<>();
        for (Identifier id : files.keySet()) {
            visitTable(id, references, done, visiting, order, cyclic);
        }
        return order;
    }

    private static void visitTable(Identifier id, Map<Identifier, Set<Identifier>> references, Set<Identifier> done,
                                   Set<Identifier> visiting, List<Identifier> order, Set<Identifier> cyclic) {
        if (done.contains(id)) {
            return;
        }
        if (!visiting.add(id)) {
            markLoop(id, visiting, cyclic);
            return;
        }
        for (Identifier ref : references.getOrDefault(id, Set.of())) {
            visitTable(ref, references, done, visiting, order, cyclic);
        }
        visiting.remove(id);
        done.add(id);
        order.add(id);
    }

    /** A loop: every table from the first visit of {@code id} on is part of it. */
    private static void markLoop(Identifier id, Set<Identifier> visiting, Set<Identifier> cyclic) {
        boolean inLoop = false;
        for (Identifier open : visiting) {
            inLoop |= open.equals(id);
            if (inLoop) {
                cyclic.add(open);
            }
        }
    }

    private static void collectTableReferences(JsonElement element, String namespace, Set<Identifier> tables, Set<Identifier> out) {
        if (element.isJsonArray()) {
            element.getAsJsonArray().forEach(child -> collectTableReferences(child, namespace, tables, out));
        } else if (element.isJsonObject()) {
            for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
                JsonElement value = entry.getValue();
                if (entry.getKey().equals("table") && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
                    addTableReference(value.getAsString(), namespace, tables, out);
                } else {
                    collectTableReferences(value, namespace, tables, out);
                }
            }
        }
    }

    private static void addTableReference(String reference, String namespace, Set<Identifier> tables, Set<Identifier> out) {
        Identifier ref = reference.contains(":") ? Identifier.tryParse(reference) : Identifier.tryBuild(namespace, reference);
        if (ref != null && tables.contains(ref)) {
            out.add(ref);
        }
    }

    /** Reads one table; {@code context} names the table and holds the tables read before it. */
    static RewardTable parse(ParseContext context, JsonObject source) {
        Identifier id = context.quest();
        JsonObject json = context.canonical(Definitions.REWARD_TABLE, source);
        Component title = context.translatableText(json, "title", ParseContext.langKey("reward_table", id, "title"));
        if (title == null) {
            title = Component.translatableWithFallback(ParseContext.langKey("reward_table", id, "title"),
                    ParseContext.prettify(id.getPath()));
        }
        List<RewardTable.Entry> entries = RewardTypes.parseTableEntries(context, json, BookParser.rewardTableEntryKey(id));
        if (entries.isEmpty()) {
            throw new JsonParseException("Reward table must contain at least one reward");
        }
        RewardTable.CrateDrops crateDrops = json.has("crate_drops")
                ? parseCrateDrops(GsonHelper.getAsJsonObject(json, "crate_drops"))
                : null;
        RewardTable.CrateLook crateLook = json.has("crate")
                ? parseCrateLook(context, id, GsonHelper.getAsJsonObject(json, "crate"))
                : null;
        return new RewardTable(id, title, context.optionalIcon(json, "icon"),
                GsonHelper.getAsBoolean(json, "hide_preview", false), entries, crateDrops, crateLook);
    }

    /** {@code crate: {name: "Epic Crate", color: "#FF5500", glow: true}}; every field is optional. */
    private static RewardTable.CrateLook parseCrateLook(ParseContext context, Identifier id, JsonObject json) {
        Component name = context.translatableText(json, "name", ParseContext.langKey("reward_table", id, "crate_name"));
        Integer color = null;
        if (json.has("color")) {
            color = parseCrateColor(json.get("color"));
        }
        return new RewardTable.CrateLook(name, color, GsonHelper.getAsBoolean(json, "glow", false));
    }

    /** {@code "#RRGGBB"}, {@code "RRGGBB"} or an RGB number. */
    static int parseCrateColor(JsonElement element) {
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber()) {
            return element.getAsInt() & 0xFFFFFF;
        }
        String raw = element.isJsonPrimitive() ? element.getAsString().trim() : "";
        String hex = raw.startsWith("#") ? raw.substring(1) : raw;
        if (!hex.matches("[0-9a-fA-F]{6}")) {
            throw new JsonParseException("'crate.color' must be an RGB color like \"#FF5500\", got '" + raw + "'");
        }
        return Integer.parseInt(hex, 16);
    }

    /**
     * {@code crate_drops: {chance: 0.02, only: ["#minecraft:undead"], exclude: ["minecraft:zombie"]}}. {@code only}
     * defaults to every mob; without {@code exclude}, mobs in {@code #questlines:no_reward_crates} are left out.
     */
    static RewardTable.CrateDrops parseCrateDrops(JsonObject json) {
        float chance = GsonHelper.getAsFloat(json, "chance");
        if (!(chance > 0 && chance <= 1)) {
            throw new JsonParseException("'crate_drops.chance' must be above 0 and at most 1, got " + chance);
        }
        RewardTable.Mobs only = json.has("only") ? parseMobs(json.get("only"), "only") : RewardTable.Mobs.NONE;
        RewardTable.Mobs exclude = json.has("exclude")
                ? parseMobs(json.get("exclude"), "exclude")
                : new RewardTable.Mobs(List.of(RewardTable.CrateDrops.DEFAULT_EXCLUDE), Set.of());
        return new RewardTable.CrateDrops(chance, only, exclude);
    }

    /** One entity id or {@code #tag}, or a list of them. */
    private static RewardTable.Mobs parseMobs(JsonElement json, String field) {
        List<String> entries = new ArrayList<>();
        if (json.isJsonArray()) {
            for (JsonElement element : json.getAsJsonArray()) {
                entries.add(GsonHelper.convertToString(element, field + " entry"));
            }
        } else {
            entries.add(GsonHelper.convertToString(json, field));
        }
        List<TagKey<EntityType<?>>> tags = new ArrayList<>();
        Set<Identifier> entities = new HashSet<>();
        for (String entry : entries) {
            if (entry.startsWith("#")) {
                tags.add(TagKey.create(Registries.ENTITY_TYPE, Identifier.parse(entry.substring(1))));
            } else {
                entities.add(knownEntity(entry, field));
            }
        }
        return new RewardTable.Mobs(tags, entities);
    }

    private static Identifier knownEntity(String entry, String field) {
        Identifier entity = Identifier.parse(entry);
        if (!BuiltInRegistries.ENTITY_TYPE.containsKey(entity)) {
            throw new JsonParseException("Unknown entity '" + entity + "' in 'crate_drops." + field + "'");
        }
        return entity;
    }
}
