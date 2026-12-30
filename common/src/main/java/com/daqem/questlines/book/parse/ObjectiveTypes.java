package com.daqem.questlines.book.parse;

import com.daqem.arc.api.condition.ICondition;
import com.daqem.questlines.api.EditableType;
import com.daqem.arc.api.condition.IConditionType;
import com.daqem.arc.registry.ArcRegistry;
import com.daqem.questlines.book.objective.CheckmarkObjective;
import com.daqem.questlines.book.objective.ComponentMatch;
import com.daqem.questlines.book.objective.ConditionObjective;
import com.daqem.questlines.book.objective.CustomObjective;
import com.daqem.questlines.book.objective.FluidMatcher;
import com.daqem.questlines.book.objective.HaveAdvancementObjective;
import com.daqem.questlines.book.objective.HaveItemObjective;
import com.daqem.questlines.book.objective.ItemMatcher;
import com.daqem.questlines.book.objective.LocationObjective;
import com.daqem.questlines.book.objective.Objective;
import com.daqem.questlines.book.objective.ObjectiveProperties;
import com.daqem.questlines.book.objective.QuestObjective;
import com.daqem.questlines.book.objective.StageObjective;
import com.daqem.questlines.book.objective.StatObjective;
import com.daqem.questlines.book.objective.SubmitFluidObjective;
import com.daqem.questlines.book.objective.SubmitXpObjective;
import com.daqem.questlines.engine.Stages;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import net.minecraft.resources.Identifier;
import net.minecraft.util.GsonHelper;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.SortedMap;

/**
 * Objective types by name, each registered once with its fields and its parser. The fields drive the editor's
 * inspector, the exported schema and the check every objective gets before its parser runs. Event presets and
 * {@code arc} are read by {@link EventObjectiveParser}; other mods register their types through
 * {@link com.daqem.questlines.api.QuestlinesApi#registerObjectiveType}.
 */
public final class ObjectiveTypes {

    private static final Identifier DEFAULT_STAT_TYPE = Identifier.withDefaultNamespace("custom");

    @FunctionalInterface
    public interface Parser {
        Objective parse(ParseContext context, JsonObject json, ObjectiveProperties properties);
    }

    /** Data component requirements of item matchers, see {@link ComponentMatch}. */
    static final String COMPONENTS = " components:object predicates:object";

    /** Objective types; each also gets the fields every objective has, which {@link ObjectiveParser} reads. */
    private static final TypeRegistry<Parser> TYPES = new TypeRegistry<>("objective",
            EditableType.of("id count:positive optional:bool hidden_until_previous:bool title icon:item"));

    static {
        EventObjectiveParser.types().forEach((name, fields) ->
                register(name, fields, (context, json, properties) -> EventObjectiveParser.parse(context, name, json, properties)));
        register("have_item", EditableType.of("item:item consume:bool only_from_crafting:bool" + COMPONENTS), (context, json, properties) -> {
            ItemMatcher item = itemMatcher(context, json);
            boolean consume = GsonHelper.getAsBoolean(json, "consume", false);
            if (GsonHelper.getAsBoolean(json, "only_from_crafting", false)) {
                if (consume) {
                    throw new JsonParseException("'only_from_crafting' cannot be combined with 'consume': crafted items are counted as they are made");
                }
                return EventObjectiveParser.crafted(context, json, properties, item);
            }
            return new HaveItemObjective(properties, item, consume);
        });
        register("submit_item", EditableType.of("item:item" + COMPONENTS), (context, json, properties) -> {
            if (GsonHelper.getAsBoolean(json, "only_from_crafting", false)) {
                throw new JsonParseException("'only_from_crafting' is not supported on submit_item; use have_item");
            }
            return new HaveItemObjective(properties, itemMatcher(context, json), true);
        });
        register("submit_fluid", EditableType.of("fluid:fluid amount:positive buckets:positive"), (context, json, properties) -> {
            try {
                return new SubmitFluidObjective(properties, FluidMatcher.parse(GsonHelper.getAsString(json, "fluid")));
            } catch (IllegalArgumentException e) {
                throw new JsonParseException(e.getMessage(), e);
            }
        });
        register("submit_xp", EditableType.of("levels amount:positive"), (context, json, properties) -> {
            boolean levels = json.has("levels")
                    && (json.get("levels").getAsJsonPrimitive().isNumber()
                    || GsonHelper.getAsBoolean(json, "levels", false));
            return new SubmitXpObjective(properties, levels);
        });
        register("have_advancement", EditableType.of("advancement/~id"), (context, json, properties) -> {
            return new HaveAdvancementObjective(properties, Identifier.parse(GsonHelper.getAsString(json, "advancement")));
        });
        register("stat", EditableType.of("stat stat_type"), (context, json, properties) -> {
            Identifier statType = json.has("stat_type")
                    ? Identifier.parse(GsonHelper.getAsString(json, "stat_type"))
                    : DEFAULT_STAT_TYPE;
            Identifier statId = Identifier.parse(GsonHelper.getAsString(json, "stat"));
            return new StatObjective(properties, statType, statId);
        });
        register("in_dimension", EditableType.of("dimension"), (context, json, properties) -> new LocationObjective.InDimension(
                properties, Identifier.parse(GsonHelper.getAsString(json, "dimension"))));
        register("in_biome", EditableType.of("biome"), (context, json, properties) -> {
            String raw = GsonHelper.getAsString(json, "biome");
            boolean isTag = raw.startsWith("#");
            return new LocationObjective.InBiome(properties, Identifier.parse(isTag ? raw.substring(1) : raw), isTag);
        });
        register("in_structure", EditableType.of("structure"), (context, json, properties) -> {
            String raw = GsonHelper.getAsString(json, "structure");
            boolean isTag = raw.startsWith("#");
            return new LocationObjective.InStructure(properties, Identifier.parse(isTag ? raw.substring(1) : raw), isTag);
        });
        register("in_area", EditableType.of("dimension min/from max/to center/pos radius:number"), ObjectiveTypes::parseInArea);
        register("condition", EditableType.of("conditions:conditions"), (context, json, properties) -> new ConditionObjective(
                properties, parseArcConditions(context.quest(), json)));
        register("quest", EditableType.of("quest:quest"), (context, json, properties) -> new QuestObjective(
                properties, BookParser.resolveReference(context.quest(), GsonHelper.getAsString(json, "quest"))));
        register("stage", EditableType.of("stage"), (context, json, properties) -> new StageObjective(properties, stageName(json)));
        register("checkmark", EditableType.EMPTY, (context, json, properties) -> new CheckmarkObjective(properties));
        register("custom", EditableType.EMPTY, (context, json, properties) -> new CustomObjective(properties));
    }

    /** Reads {@code item} with its optional {@code components} and {@code predicates}. */
    public static ItemMatcher itemMatcher(ParseContext context, JsonObject json) {
        ItemMatcher item;
        try {
            item = ItemMatcher.parse(GsonHelper.getAsString(json, "item"));
        } catch (IllegalArgumentException e) {
            throw new JsonParseException(e.getMessage(), e);
        }
        return item.withComponents(ComponentMatch.parse(context.ops(), json));
    }

    /** Reads and validates {@code "stage"}; shared with the {@code stage} reward. */
    public static String stageName(JsonObject json) {
        String stage = GsonHelper.getAsString(json, "stage");
        if (!Stages.isValid(stage)) {
            throw new JsonParseException("Invalid stage '" + stage + "': use lowercase letters, digits and _ . : / - (at most 64)");
        }
        return stage;
    }

    private ObjectiveTypes() {
    }

    /**
     * Registers an objective type with its own fields, see {@link TypeRegistry#register}. Names without a namespace
     * belong to Questlines; other mods use {@code modid:name}.
     */
    public static void register(String name, EditableType fields, Parser parser) {
        TYPES.register(name, fields, parser);
    }

    public static @Nullable TypeRegistry.Type<Parser> get(String name) {
        return TYPES.get(name);
    }

    /** The fields of every objective type, by name. */
    public static SortedMap<String, EditableType> types() {
        return TYPES.fields();
    }

    /** Parses one or more Arc conditions from a JSON object ({@code conditions: [...]} or {@code condition: {...}}). */
    public static List<ICondition> parseArcConditions(Identifier owner, JsonObject json) {
        List<ICondition> list = new ArrayList<>();
        if (json.has("conditions")) {
            for (JsonElement element : GsonHelper.getAsJsonArray(json, "conditions")) {
                list.add(parseArcCondition(owner, GsonHelper.convertToJsonObject(element, "condition")));
            }
        } else if (json.has("condition")) {
            list.add(parseArcCondition(owner, GsonHelper.getAsJsonObject(json, "condition")));
        } else {
            throw new JsonParseException("Condition objective needs a 'conditions' array or 'condition' object");
        }
        if (list.isEmpty()) {
            throw new JsonParseException("Condition objective must have at least one condition");
        }
        return list;
    }

    public static ICondition parseArcCondition(Identifier owner, JsonObject json) {
        Identifier typeId = Identifier.parse(GsonHelper.getAsString(json, "type"));
        IConditionType<?> type = ArcRegistry.CONDITION.getOptional(typeId)
                .orElseThrow(() -> new JsonParseException("Unknown Arc condition '" + typeId + "'"));
        try {
            return type.getSerializer().fromJson(owner, json);
        } catch (RuntimeException e) {
            throw new JsonParseException("Invalid Arc condition '" + typeId + "': " + e.getMessage(), e);
        }
    }

    private static LocationObjective.InArea parseInArea(ParseContext context, JsonObject json, ObjectiveProperties properties) {
        Identifier dimension = json.has("dimension") ? Identifier.parse(GsonHelper.getAsString(json, "dimension")) : null;
        if (json.has("radius")) {
            double radius = GsonHelper.getAsDouble(json, "radius");
            double[] center;
            if (json.has("center")) {
                center = readVec3(json.get("center"), "center");
            } else {
                center = new double[]{
                        GsonHelper.getAsDouble(json, "x"),
                        GsonHelper.getAsDouble(json, "y"),
                        GsonHelper.getAsDouble(json, "z")
                };
            }
            return LocationObjective.InArea.sphere(properties, dimension, center[0], center[1], center[2], radius);
        }
        double[] min;
        double[] max;
        if (json.has("min") && json.has("max")) {
            min = readVec3(json.get("min"), "min");
            max = readVec3(json.get("max"), "max");
        } else {
            min = new double[]{
                    GsonHelper.getAsDouble(json, "x1"),
                    GsonHelper.getAsDouble(json, "y1"),
                    GsonHelper.getAsDouble(json, "z1")
            };
            max = new double[]{
                    GsonHelper.getAsDouble(json, "x2"),
                    GsonHelper.getAsDouble(json, "y2"),
                    GsonHelper.getAsDouble(json, "z2")
            };
        }
        return LocationObjective.InArea.box(properties, dimension, min[0], min[1], min[2], max[0], max[1], max[2]);
    }

    private static double[] readVec3(JsonElement element, String field) {
        if (element.isJsonArray()) {
            JsonArray arr = element.getAsJsonArray();
            if (arr.size() != 3) {
                throw new JsonParseException("'" + field + "' must have 3 coordinates [x, y, z]");
            }
            return new double[]{arr.get(0).getAsDouble(), arr.get(1).getAsDouble(), arr.get(2).getAsDouble()};
        }
        if (element.isJsonObject()) {
            JsonObject obj = element.getAsJsonObject();
            return new double[]{
                    GsonHelper.getAsDouble(obj, "x"),
                    GsonHelper.getAsDouble(obj, "y"),
                    GsonHelper.getAsDouble(obj, "z")
            };
        }
        throw new JsonParseException("'" + field + "' must be [x, y, z] or {x, y, z}");
    }
}
