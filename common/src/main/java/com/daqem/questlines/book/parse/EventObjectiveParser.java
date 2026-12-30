package com.daqem.questlines.book.parse;

import com.daqem.arc.api.action.IAction;
import com.daqem.arc.data.ActionManager;
import com.daqem.questlines.Questlines;
import com.daqem.questlines.api.EditableType;
import com.daqem.arc.data.RegistryOpsContext;
import com.daqem.questlines.book.objective.ComponentMatch;
import com.daqem.questlines.book.objective.CountMode;
import com.daqem.questlines.book.objective.DisplayNames;
import com.daqem.questlines.book.objective.EventObjective;
import com.daqem.questlines.book.objective.EventPreset;
import com.daqem.questlines.book.objective.EventTarget;
import com.daqem.questlines.book.objective.ItemMatcher;
import com.daqem.questlines.book.objective.LocationObjective;
import com.daqem.questlines.book.objective.ObjectiveProperties;
import com.daqem.questlines.integration.arc.ItemComponentsCondition;
import com.daqem.questlines.integration.arc.QuestlinesArc;
import com.google.common.base.Suppliers;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.GsonHelper;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Turns preset objectives ({@code break_block}, {@code craft}, {@code travel}, ...) and raw {@code arc} objectives
 * into {@link EventObjective}s with an embedded Arc action. No separate Arc file is needed.
 */
public final class EventObjectiveParser {

    /** The fields every event objective has. */
    private static final String EVENT = " count_mode:" + EditableType.choices(CountMode.values()) + " anti_exploit:bool conditions:conditions";
    /** The {@code mode}s of {@code travel}, see {@link #normalizeTravelMode}. */
    private static final List<String> TRAVEL_MODES = List.of("walk", "sprint", "swim", "crouch", "elytra", "ride");

    private EventObjectiveParser() {
    }

    /** The objective types read here and their own fields; {@link ObjectiveTypes} registers them. */
    static Map<String, EditableType> types() {
        Map<String, EditableType> types = new LinkedHashMap<>();
        EventPreset.all().forEach((name, preset) -> {
            EventTarget t = preset.target();
            types.put(name, EditableType.of(EVENT + (t == EventTarget.NONE ? "" : " " + t.singleField + ":" + t.singleField + " " + t.listField + ":list")
                    + (t == EventTarget.ITEM ? ObjectiveTypes.COMPONENTS : "")));
        });
        types.put("arc", EditableType.of("action:arc_action" + EVENT));
        types.put("travel", EditableType.of("mode:" + String.join("|", TRAVEL_MODES) + " distance:positive" + EVENT));
        types.put("earn_advancement", EditableType.of("advancement" + EVENT));
        types.put("change_dimension", EditableType.of("dimension" + EVENT));
        types.put("add_effect", EditableType.of("effect" + EVENT));
        return types;
    }

    static EventObjective parse(ParseContext context, String type, JsonObject json, ObjectiveProperties properties) {
        JsonArray conditions = new JsonArray();
        Event event = switch (type) {
            case "arc" -> arc(json, properties);
            case "travel" -> travel(json, properties);
            case "earn_advancement" -> earnAdvancement(json, properties, conditions);
            case "change_dimension" -> changeDimension(json, properties, conditions);
            case "add_effect" -> addEffect(json, properties, conditions);
            default -> preset(context, EventPreset.get(type), json, properties, conditions);
        };

        if (GsonHelper.getAsBoolean(json, "anti_exploit", false)) {
            JsonObject antiExploit = new JsonObject();
            antiExploit.addProperty("type", "arc:not_in_block_pos_cache");
            conditions.add(antiExploit);
        }
        addCustomConditions(json, conditions);

        IAction action = buildAction(context, properties.id(), event.arcAction(), conditions, event.countMode());
        return new EventObjective(properties, EventObjective.presetType(type), event.countMode(), event.description(),
                event.icon(), action).withIcons(event.icons());
    }

    /**
     * What one objective type adds to its {@link EventObjective}: the Arc action it listens to, how progress counts,
     * its description and its icons. Conditions are added to the shared list as the type is read.
     */
    private record Event(String arcAction, CountMode countMode, Component description,
                         Supplier<ItemStackTemplate> icon, Supplier<List<ItemStackTemplate>> icons) {

        Event(String arcAction, CountMode countMode, Component description, Supplier<ItemStackTemplate> icon) {
            this(arcAction, countMode, description, icon, List::of);
        }
    }

    /** {@code {"type": "arc", "action": "arc:on_jump"}}: any Arc action, described by its name. */
    private static Event arc(JsonObject json, ObjectiveProperties properties) {
        String arcAction = GsonHelper.getAsString(json, "action");
        CountMode countMode = CountMode.parse(GsonHelper.getAsString(json, "count_mode", "occurrences"));
        Identifier actionId = Identifier.parse(arcAction);
        Component actionName = Component.translatableWithFallback(
                "arc.action." + actionId.getPath(), ParseContext.prettify(actionId.getPath().replaceFirst("^on_", "")));
        Component description = Questlines.API.translatable("objective.arc", actionName, properties.count());
        return new Event(arcAction, countMode, description, () -> null);
    }

    private static Event travel(JsonObject json, ObjectiveProperties properties) {
        String mode = normalizeTravelMode(GsonHelper.getAsString(json, "mode", "walk"));
        String arcAction = travelArcAction(mode);
        CountMode countMode = countMode(json, CountMode.DISTANCE);
        Component description = Questlines.API.translatable("objective.travel." + mode, properties.count());
        return new Event(arcAction, countMode, description, Suppliers.memoize(() -> travelIcon(mode)));
    }

    private static Event earnAdvancement(JsonObject json, ObjectiveProperties properties, JsonArray conditions) {
        CountMode countMode = countMode(json, CountMode.OCCURRENCES);
        Component description;
        if (json.has("advancement")) {
            Identifier advId = Identifier.parse(GsonHelper.getAsString(json, "advancement"));
            conditions.add(condition("arc:advancement", "id", advId.toString()));
            description = countedDescription("objective.earn_advancement", properties.count(), DisplayNames.advancement(advId));
        } else {
            Component any = Questlines.API.translatable("objective.target.any.advancement");
            description = Questlines.API.translatable("objective.earn_advancement", properties.count(), any);
        }
        return new Event("arc:on_advancement", countMode, description,
                Suppliers.memoize(() -> new ItemStackTemplate(Items.KNOWLEDGE_BOOK)));
    }

    private static Event changeDimension(JsonObject json, ObjectiveProperties properties, JsonArray conditions) {
        CountMode countMode = countMode(json, CountMode.OCCURRENCES);
        if (!json.has("dimension")) {
            Component any = Questlines.API.translatable("objective.target.any.dimension");
            return new Event("arc:on_change_dimension", countMode,
                    countedDescription("objective.change_dimension", properties.count(), any),
                    Suppliers.memoize(() -> new ItemStackTemplate(Items.COMPASS)));
        }
        Identifier dimId = Identifier.parse(GsonHelper.getAsString(json, "dimension"));
        conditions.add(condition("arc:dimension", "dimension", dimId.toString()));
        return new Event("arc:on_change_dimension", countMode,
                countedDescription("objective.change_dimension", properties.count(), DisplayNames.dimension(dimId)),
                Suppliers.memoize(() -> LocationObjective.dimensionIcon(dimId)));
    }

    private static Event addEffect(JsonObject json, ObjectiveProperties properties, JsonArray conditions) {
        CountMode countMode = countMode(json, CountMode.OCCURRENCES);
        if (!json.has("effect")) {
            Component any = Questlines.API.translatable("objective.target.any.effect");
            return new Event("arc:on_add_effect", countMode,
                    countedDescription("objective.add_effect", properties.count(), any),
                    Suppliers.memoize(() -> new ItemStackTemplate(Items.POTION)));
        }
        String effectStr = GsonHelper.getAsString(json, "effect");
        Identifier effectId = Identifier.parse(effectStr);
        if (!BuiltInRegistries.MOB_EFFECT.containsKey(effectId)) {
            throw new JsonParseException("Unknown effect '" + effectStr + "'");
        }
        conditions.add(condition("arc:effect", "effect", effectId.toString()));
        Component effectName = BuiltInRegistries.MOB_EFFECT.getOptional(effectId)
                .map(MobEffect::getDisplayName)
                .orElse(Component.literal(effectStr));
        return new Event("arc:on_add_effect", countMode,
                countedDescription("objective.add_effect", properties.count(), effectName),
                Suppliers.memoize(() -> effectIcon(effectId)));
    }

    /**
     * A preset from {@link EventPreset}: its targets become a condition, and name and icon the objective. Item
     * targets may also match item components.
     */
    private static Event preset(ParseContext context, EventPreset preset, JsonObject json, ObjectiveProperties properties,
                                JsonArray conditions) {
        CountMode countMode = countMode(json, preset.countMode());
        EventTarget target = preset.target();
        List<String> targets = PresetTargets.read(json, target);
        Component targetName;
        Supplier<ItemStackTemplate> icon = () -> null;
        Supplier<List<ItemStackTemplate>> icons = List::of;
        if (!targets.isEmpty()) {
            conditions.add(targetCondition(target, targets));
            targetName = PresetTargets.names(target, targets);
            // Spawn egg and tag lookups need item components and tags, which are bound after the book is parsed.
            String first = targets.getFirst();
            ComponentMatch match = target == EventTarget.ITEM ? ComponentMatch.parse(context.ops(), json) : ComponentMatch.NONE;
            if (!match.isEmpty()) {
                conditions.add(ItemComponentsCondition.json(json));
                icon = Suppliers.memoize(() -> ItemMatcher.parse(first).withComponents(match).icon());
            } else {
                icon = Suppliers.memoize(() -> PresetTargets.icon(target, first));
                List<String> allTargets = List.copyOf(targets);
                icons = Suppliers.memoize(() -> PresetTargets.icons(target, allTargets));
            }
        } else {
            if (target == EventTarget.ITEM && (json.has("components") || json.has("predicates"))) {
                ComponentMatch.parse(context.ops(), json);
                conditions.add(ItemComponentsCondition.json(json));
            }
            targetName = Questlines.API.translatable("objective.target.any." + target.name().toLowerCase(Locale.ROOT));
        }
        Component description = Questlines.API.translatable("objective." + preset.name(), properties.count(), targetName);
        return new Event(preset.arcAction(), countMode, description, icon, icons);
    }

    /** {@code count_mode} when set, else the type's own. */
    private static CountMode countMode(JsonObject json, CountMode fallback) {
        return json.has("count_mode") ? CountMode.parse(GsonHelper.getAsString(json, "count_mode")) : fallback;
    }

    /** {@code <key>.single} for a count of one, else {@code <key>} with the count. */
    private static Component countedDescription(String key, int count, Component name) {
        return count == 1
                ? Questlines.API.translatable(key + ".single", name)
                : Questlines.API.translatable(key, count, name);
    }

    /** An Arc condition {@code {"type": type, field: value}}. */
    private static JsonObject condition(String type, String field, String value) {
        JsonObject condition = new JsonObject();
        condition.addProperty("type", type);
        condition.addProperty(field, value);
        return condition;
    }

    /** The Arc condition that matches any of {@code targets}. */
    private static JsonObject targetCondition(EventTarget target, List<String> targets) {
        JsonObject condition = new JsonObject();
        condition.addProperty("type", target.conditionType);
        JsonArray values = new JsonArray();
        targets.forEach(values::add);
        condition.add(target.conditionField, values);
        return condition;
    }

    /** The objective's own {@code conditions}, added after the ones its type makes. */
    private static void addCustomConditions(JsonObject json, JsonArray conditions) {
        if (json.has("conditions")) {
            for (JsonElement condition : GsonHelper.getAsJsonArray(json, "conditions")) {
                conditions.add(condition);
            }
        }
    }

    /**
     * {@code have_item} with {@code only_from_crafting}: counts matching items as the player crafts them (Knot's
     * craft event through {@code arc:on_craft_item}), so picked up, traded or given items never count.
     */
    public static EventObjective crafted(ParseContext context, JsonObject json, ObjectiveProperties properties, ItemMatcher item) {
        JsonArray conditions = new JsonArray();
        conditions.add(targetCondition(EventTarget.ITEM, List.of(item.serialize())));
        if (!item.components().isEmpty()) {
            conditions.add(ItemComponentsCondition.json(json));
        }
        addCustomConditions(json, conditions);
        IAction action = buildAction(context, properties.id(), "arc:on_craft_item", conditions, CountMode.ITEM_COUNT);
        Component description = Questlines.API.translatable("objective.have_item.crafted", properties.count(), item.name());
        return new EventObjective(properties, Questlines.API.getId("have_item"), CountMode.ITEM_COUNT, description,
                Suppliers.memoize(item::icon), action);
    }

    private static String normalizeTravelMode(String raw) {
        return switch (raw.toLowerCase(Locale.ROOT)) {
            case "walk" -> "walk";
            case "sprint" -> "sprint";
            case "swim" -> "swim";
            case "crouch", "sneak" -> "crouch";
            case "elytra", "fly" -> "elytra";
            case "ride", "horse" -> "ride";
            default -> throw new JsonParseException("Unknown travel mode '" + raw
                    + "' (expected walk, sprint, swim, crouch, elytra or ride)");
        };
    }

    private static String travelArcAction(String mode) {
        return switch (mode) {
            case "walk" -> "arc:on_walk";
            case "sprint" -> "arc:on_sprint";
            case "swim" -> "arc:on_swim";
            case "crouch" -> "arc:on_crouch";
            case "elytra" -> "arc:on_elytra_fly";
            case "ride" -> "arc:on_horse_ride";
            default -> throw new IllegalStateException("Unexpected travel mode: " + mode);
        };
    }

    private static ItemStackTemplate travelIcon(String mode) {
        return switch (mode) {
            case "swim" -> new ItemStackTemplate(Items.WATER_BUCKET);
            case "elytra" -> new ItemStackTemplate(Items.ELYTRA);
            case "ride" -> new ItemStackTemplate(Items.SADDLE);
            default -> new ItemStackTemplate(Items.LEATHER_BOOTS);
        };
    }

    private static ItemStackTemplate effectIcon(Identifier effectId) {
        return BuiltInRegistries.MOB_EFFECT.getOptional(effectId)
                .map(effect -> {
                    PotionContents contents = new PotionContents(Optional.empty(), Optional.of(effect.getColor()), List.of(), Optional.empty());
                    return new ItemStackTemplate(Items.POTION, DataComponentPatch.builder().set(DataComponents.POTION_CONTENTS, contents).build());
                })
                .orElseGet(() -> new ItemStackTemplate(Items.POTION));
    }

    private static IAction buildAction(ParseContext context, String objective, String arcAction, JsonArray conditions, CountMode countMode) {
        Identifier quest = context.quest();
        JsonObject reward = new JsonObject();
        reward.addProperty("type", QuestlinesArc.OBJECTIVE_PROGRESS_ID.toString());
        reward.addProperty("quest", quest.toString());
        reward.addProperty("objective", objective);
        reward.addProperty("count_mode", countMode.name().toLowerCase(Locale.ROOT));
        Identifier actionId = Identifier.fromNamespaceAndPath(quest.getNamespace(), quest.getPath() + "/" + objective);
        try {
            // Conditions such as questlines:item_components decode registry-backed values with the book's ops.
            return RegistryOpsContext.withOps(context.ops(), () -> action(actionId, arcAction, conditions, reward));
        } catch (RuntimeException e) {
            throw new JsonParseException("Invalid Arc action for objective '" + objective + "': " + e.getMessage(), e);
        }
    }

    /**
     * Builds a {@code fail_on} Arc action, {@code {"action": "arc:on_hurt_entity", "conditions": [...]}}, that fails
     * the quest when it fires while the quest is active.
     */
    public static IAction parseFailAction(Identifier quest, int index, JsonObject json) {
        String arcAction = GsonHelper.getAsString(json, "action");
        JsonArray conditions = json.has("conditions") ? GsonHelper.getAsJsonArray(json, "conditions").deepCopy() : new JsonArray();
        JsonObject reward = new JsonObject();
        reward.addProperty("type", QuestlinesArc.FAIL_QUEST_ID.toString());
        reward.addProperty("quest", quest.toString());
        Identifier actionId = Identifier.fromNamespaceAndPath(quest.getNamespace(), quest.getPath() + "/fail_on/" + index);
        try {
            return action(actionId, arcAction, conditions, reward);
        } catch (RuntimeException e) {
            throw new JsonParseException("Invalid Arc action in 'fail_on': " + e.getMessage(), e);
        }
    }

    private static IAction action(Identifier actionId, String arcAction, JsonArray conditions, JsonObject reward) {
        JsonObject holder = new JsonObject();
        holder.addProperty("type", QuestlinesArc.HOLDER_ID.toString());
        holder.addProperty("id", QuestlinesArc.HOLDER_ID.toString());
        JsonArray rewards = new JsonArray();
        rewards.add(reward);
        JsonObject action = new JsonObject();
        action.addProperty("type", arcAction);
        action.add("holder", holder);
        action.add("conditions", conditions);
        action.add("rewards", rewards);
        return ActionManager.fromJson(actionId, action);
    }
}
