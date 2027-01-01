package com.daqem.questlines.importer.ftb;

import com.daqem.questlines.book.parse.BookParser;
import com.daqem.questlines.engine.Stages;
import com.daqem.questlines.importer.ImportIdMap;
import com.daqem.questlines.importer.ImportIds;
import com.daqem.questlines.importer.ImportReport;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Converts the tasks of an FTB quest into Questlines objectives. Tasks without a counterpart become custom objectives
 * that only commands or a progress import can complete.
 */
final class FtbObjectiveConverter {

    private final FtbConversion conversion;
    private final ImportReport report;
    private final FtbLocalizedText text;
    private final FtbItems items;

    /** One task being converted: its NBT, the objective it fills and where report entries point. */
    private record Task(JsonObject nbt, JsonObject objective, String source, String target) {
        String str(String key) {
            return Nbt.str(nbt, key);
        }

        void put(String key, String value) {
            objective.addProperty(key, value);
        }
    }

    FtbObjectiveConverter(FtbConversion conversion, FtbLocalizedText text, FtbItems items) {
        this.conversion = conversion;
        this.report = conversion.report();
        this.text = text;
        this.items = items;
    }

    /** The objectives of a quest's tasks, recording their ids in the id map. */
    JsonArray objectives(JsonObject questNbt, Identifier questId, boolean consumeDefault) {
        String quest = questId.toString();
        JsonArray objectives = new JsonArray();
        ImportIds names = new ImportIds();
        List<JsonObject> tasks = Nbt.compounds(questNbt, "tasks");
        Map<String, String> oldObjectives = previousObjectives(tasks, quest, names);
        for (JsonObject task : tasks) {
            String taskHex = Nbt.hex(task.get("id"));
            String objectiveId = taskHex != null && oldObjectives.containsKey(taskHex) ? oldObjectives.get(taskHex)
                    : names.allocate("objective", ImportIds.slug(taskBaseName(task), "task"));
            JsonObject objective = objective(task, taskHex, objectiveId, questId, consumeDefault);
            objectives.add(objective);
            if (taskHex != null) {
                conversion.ids().objectives.put(taskHex, new ImportIdMap.ObjectiveRef(quest, objectiveId,
                        objective.has("count") ? objective.get("count").getAsInt()
                                : objective.has("amount") ? objective.get("amount").getAsInt() : 1));
            }
            report.count("objectives", 1);
        }
        return objectives;
    }

    /** Objective ids from an earlier import of the same quest, by task hex id, reserved in {@code names}. */
    private Map<String, String> previousObjectives(List<JsonObject> tasks, String quest, ImportIds names) {
        Map<String, String> oldObjectives = new HashMap<>();
        ImportIdMap previous = conversion.previous();
        if (previous == null) {
            return oldObjectives;
        }
        for (JsonObject task : tasks) {
            String taskHex = Nbt.hex(task.get("id"));
            ImportIdMap.ObjectiveRef old = taskHex == null ? null : previous.objectives.get(taskHex);
            if (old != null && old.quest().equals(quest) && names.reserve("objective", old.objective())) {
                oldObjectives.put(taskHex, old.objective());
            }
        }
        return oldObjectives;
    }

    /** The name an objective id is made from: what the task targets. */
    static String taskBaseName(JsonObject task) {
        String type = taskType(task);
        return switch (type) {
            case "item" -> path(FtbItems.stackId(task.get("item")));
            case "kill" -> "kill_" + path(Nbt.str(task, "entityTypeTag").isEmpty() ? Nbt.str(task, "entity") : Nbt.str(task, "entityTypeTag"));
            case "advancement" -> path(Nbt.str(task, "advancement"));
            case "dimension" -> "visit_" + path(Nbt.str(task, "dimension"));
            case "biome" -> "biome_" + path(Nbt.str(task, "biome"));
            case "structure" -> "find_" + path(Nbt.str(task, "structure"));
            case "stat" -> path(Nbt.str(task, "stat"));
            case "gamestage" -> "stage_" + Nbt.str(task, "stage");
            case "checkmark" -> "check";
            case "observation" -> "observe";
            case "fluid" -> {
                String id = FtbItems.stackId(task.get("fluid"));
                yield id.isEmpty() ? "fluid" : path(id);
            }
            default -> type;
        };
    }

    private static String path(String id) {
        String clean = id.startsWith("#") ? id.substring(1) : id;
        int colon = clean.indexOf(':');
        String path = colon < 0 ? clean : clean.substring(colon + 1);
        return path.substring(path.lastIndexOf('/') + 1);
    }

    private static String taskType(JsonObject task) {
        String type = Nbt.str(task, "type");
        return type.startsWith("ftbquests:") ? type.substring("ftbquests:".length()) : type;
    }

    private JsonObject objective(JsonObject task, @Nullable String taskHex, String objectiveId, Identifier questId,
                                 boolean consumeDefault) {
        String source = "task " + (taskHex == null ? "?" : taskHex);
        String target = questId + "#" + objectiveId;
        String type = taskType(task);
        JsonObject objective = new JsonObject();
        objective.addProperty("id", objectiveId);
        String problem = mapTask(type, new Task(task, objective, source, target), consumeDefault);
        if (problem == null) {
            problem = conversion.validator().objective(objective);
        }
        if (problem != null) {
            report.unmapped(source, target, "task " + Nbt.str(task, "type"), problem + "; replaced by a custom objective that only commands or progress import can complete");
            objective = placeholder(objectiveId, type, task);
        }
        if (taskHex != null) {
            JsonElement title = text.single(new FtbLocalizedText.Owner("task", taskHex, task), "title", "title", target,
                    BookParser.objectiveKey(questId, objectiveId));
            if (title != null) {
                objective.add("title", title);
            }
            JsonElement icon = items.icon(task, source, target);
            if (icon != null) {
                objective.add("icon", icon);
            }
        }
        if (Nbt.bool(task, "optional_task")) {
            objective.addProperty("optional", true);
        }
        return reorder(objective);
    }

    /** The custom objective that stands in for a task that cannot be imported. */
    private static JsonObject placeholder(String objectiveId, String type, JsonObject task) {
        JsonObject objective = new JsonObject();
        objective.addProperty("id", objectiveId);
        objective.addProperty("type", "custom");
        objective.addProperty("title", FtbText.escape("FTB task: " + describeTask(type, task)));
        return objective;
    }

    /** Puts {@code id} and {@code type} first, so the YAML reads well. */
    private static JsonObject reorder(JsonObject objective) {
        JsonObject ordered = new JsonObject();
        for (String key : List.of("id", "type")) {
            if (objective.has(key)) {
                ordered.add(key, objective.get(key));
            }
        }
        objective.entrySet().forEach(entry -> {
            if (!ordered.has(entry.getKey())) {
                ordered.add(entry.getKey(), entry.getValue());
            }
        });
        return ordered;
    }

    private static String describeTask(String type, JsonObject task) {
        StringBuilder out = new StringBuilder(type);
        for (String key : List.of("fluid", "to_observe", "to_interact", "entity", "value", "amount")) {
            if (task.has(key)) {
                JsonElement value = task.get(key);
                out.append(' ').append(value.isJsonPrimitive() ? value.getAsString() : value.toString());
            }
        }
        return out.toString();
    }

    /** Fills the task's objective; returns a reason when the task cannot be imported. */
    private @Nullable String mapTask(String type, Task task, boolean consumeDefault) {
        return switch (type) {
            case "item" -> itemTask(task, consumeDefault);
            case "kill" -> killTask(task);
            case "advancement" -> advancementTask(task);
            case "xp" -> xpTask(task);
            case "dimension" -> placeTask(task, "in_dimension", "dimension", "minecraft:the_nether");
            case "biome" -> placeTask(task, "in_biome", "biome", "minecraft:plains");
            case "structure" -> placeTask(task, "in_structure", "structure", "minecraft:mineshaft");
            case "location" -> locationTask(task);
            case "stat" -> statTask(task);
            case "checkmark" -> {
                task.put("type", "checkmark");
                yield null;
            }
            case "gamestage" -> stageTask(task);
            case "fluid" -> fluidTask(task);
            case "custom" -> customTask(task);
            default -> "Task type '" + task.str("type") + "' has no Questlines counterpart";
        };
    }

    private @Nullable String itemTask(Task task, boolean consumeDefault) {
        FtbItems.ItemStack item = FtbItems.stack(task.nbt().get("item"));
        if (item.error() != null) {
            return item.error();
        }
        long count = Math.max(1, Nbt.lng(task.nbt(), "count", 1));
        Boolean consumeItems = Nbt.tristate(task.nbt(), "consume_items");
        boolean consume = consumeItems != null ? consumeItems : consumeDefault;
        boolean crafted = Nbt.bool(task.nbt(), "only_from_crafting");
        if (crafted && consume) {
            report.approximated(task.source(), task.target(), "consume_items", "Crafted-only item tasks cannot consume items; the items are kept");
            consume = false;
        }
        task.put("type", consume ? "submit_item" : "have_item");
        task.put("item", item.id());
        task.objective().addProperty("count", clampCount(count, task));
        if (crafted) {
            task.objective().addProperty("only_from_crafting", true);
        }
        String match = task.str("match_components");
        if (item.components() != null && !item.components().isEmpty() && (match.equals("fuzzy") || match.equals("strict"))) {
            task.objective().add("components", item.components());
            if (match.equals("strict")) {
                report.approximated(task.source(), task.target(), "match_components", "Strict component matching became a partial match of the listed components");
            }
        }
        if (Nbt.bool(task.nbt(), "task_screen_only")) {
            report.unmapped(task.source(), task.target(), "task_screen_only", "Task screens are not supported; items can be handed in directly");
        }
        return null;
    }

    private @Nullable String killTask(Task task) {
        String tag = task.str("entityTypeTag");
        String entity = !tag.isEmpty() ? "#" + tag : task.str("entity");
        if (entity.isEmpty()) {
            entity = "minecraft:zombie";
        }
        task.put("type", "kill");
        task.put("entity", entity);
        task.objective().addProperty("count", clampCount(Math.max(1, Nbt.lng(task.nbt(), "value", 1)), task));
        if (!task.str("custom_name").isEmpty() || !task.str("nbt_filter").isEmpty()) {
            report.approximated(task.source(), task.target(), "custom_name/nbt_filter", "Kill filters on name or NBT are not imported; any " + entity + " counts");
        }
        return null;
    }

    private @Nullable String advancementTask(Task task) {
        task.put("type", "have_advancement");
        task.put("advancement", task.str("advancement"));
        if (!task.str("criterion").isEmpty()) {
            report.approximated(task.source(), task.target(), "criterion", "Needs the whole advancement, not only criterion '" + task.str("criterion") + "'");
        }
        return null;
    }

    private @Nullable String xpTask(Task task) {
        task.put("type", "submit_xp");
        if (!Nbt.bool(task.nbt(), "points")) {
            task.objective().addProperty("levels", true);
        }
        task.objective().addProperty("count", clampCount(Math.max(1, Nbt.lng(task.nbt(), "value", 1)), task));
        return null;
    }

    /** Dimension, biome and structure tasks: being in a place, with FTB's default place when none is set. */
    private @Nullable String placeTask(Task task, String type, String key, String fallback) {
        task.put("type", type);
        task.put(key, task.str(key).isEmpty() ? fallback : task.str(key));
        return null;
    }

    private @Nullable String locationTask(Task task) {
        JsonObject nbt = task.nbt();
        JsonArray pos = nbt.has("position") && nbt.get("position").isJsonArray() ? nbt.getAsJsonArray("position") : null;
        JsonArray size = nbt.has("size") && nbt.get("size").isJsonArray() ? nbt.getAsJsonArray("size") : null;
        if (pos == null || pos.size() != 3) {
            return "Location task has no position";
        }
        int[] p = {pos.get(0).getAsInt(), pos.get(1).getAsInt(), pos.get(2).getAsInt()};
        int[] s = size != null && size.size() == 3 ? new int[]{size.get(0).getAsInt(), size.get(1).getAsInt(), size.get(2).getAsInt()} : new int[]{1, 1, 1};
        task.put("type", "in_area");
        if (!Nbt.bool(nbt, "ignore_dimension")) {
            task.put("dimension", task.str("dimension").isEmpty() ? "minecraft:overworld" : task.str("dimension"));
        }
        JsonArray min = new JsonArray();
        JsonArray max = new JsonArray();
        for (int i = 0; i < 3; i++) {
            min.add(p[i]);
            max.add(p[i] + Math.max(1, s[i]));
        }
        task.objective().add("min", min);
        task.objective().add("max", max);
        return null;
    }

    private @Nullable String statTask(Task task) {
        task.put("type", "stat");
        task.put("stat", task.str("stat"));
        task.objective().addProperty("count", clampCount(Math.max(1, Nbt.lng(task.nbt(), "value", 1)), task));
        return null;
    }

    private @Nullable String stageTask(Task task) {
        String stage = task.str("stage");
        String lower = stage.toLowerCase(Locale.ROOT);
        if (!Stages.isValid(lower)) {
            return "Stage name '" + stage + "' is not a valid Questlines stage";
        }
        if (!lower.equals(stage)) {
            report.approximated(task.source(), task.target(), "stage", "Stage '" + stage + "' renamed to '" + lower + "' (stages are lowercase)");
        }
        task.put("type", "stage");
        task.put("stage", lower);
        if (Nbt.bool(task.nbt(), "team_stage")) {
            report.approximated(task.source(), task.target(), "team_stage", "Checks the player's own and server stages, not a team stage");
        }
        return null;
    }

    private @Nullable String fluidTask(Task task) {
        // 1.21: fluid: {id, amount, components}; older: fluid: "id" with amount next to it.
        JsonElement raw = task.nbt().get("fluid");
        String fluid;
        long amount;
        boolean components = false;
        if (raw != null && raw.isJsonObject()) {
            JsonObject stack = raw.getAsJsonObject();
            fluid = Nbt.str(stack, "id");
            amount = Nbt.lng(stack, "amount", 1000);
            components = stack.has("components") && stack.get("components").isJsonObject() && !stack.getAsJsonObject("components").isEmpty();
        } else {
            fluid = raw == null ? "" : raw.getAsString();
            amount = Nbt.lng(task.nbt(), "amount", 1000);
        }
        if (fluid.isEmpty() || fluid.equals("minecraft:empty")) {
            return "Fluid task has no fluid";
        }
        task.put("type", "submit_fluid");
        task.put("fluid", fluid);
        task.objective().addProperty("amount", clampCount(Math.max(1, amount), task));
        if (components) {
            report.approximated(task.source(), task.target(), "fluid components", "Any " + fluid + " counts; fluid components are not matched");
        }
        return null;
    }

    private @Nullable String customTask(Task task) {
        task.put("type", "custom");
        long max = Nbt.lng(task.nbt(), "max_progress", 1);
        if (max > 1) {
            task.objective().addProperty("count", clampCount(max, task));
        }
        report.info(task.source(), task.target(), "task custom", "Custom tasks are driven by scripts; report progress through the Questlines API or /questlines progress");
        return null;
    }

    private int clampCount(long count, Task task) {
        if (count > Integer.MAX_VALUE) {
            report.approximated(task.source(), task.target(), "count", "Count " + count + " lowered to " + Integer.MAX_VALUE);
            return Integer.MAX_VALUE;
        }
        return (int) count;
    }
}
