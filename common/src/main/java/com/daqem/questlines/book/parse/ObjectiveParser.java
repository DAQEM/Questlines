package com.daqem.questlines.book.parse;

import com.daqem.questlines.book.objective.Objective;
import com.daqem.questlines.book.objective.ObjectiveProperties;
import com.daqem.questlines.book.objective.SubmitFluidObjective;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import net.minecraft.util.GsonHelper;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Reads one entry of a quest's {@code objectives}: checks it against its type's fields, reads the fields every
 * objective shares, then hands it to the type's parser from {@link ObjectiveTypes}.
 */
final class ObjectiveParser {

    private static final Pattern OBJECTIVE_ID = Pattern.compile("[a-z0-9_.-]+");

    private ObjectiveParser() {
    }

    /** {@code index} is the objective's position, its id when the objective sets none. */
    static Objective parse(ParseContext context, JsonObject source, int index) {
        String type = stripNamespace(GsonHelper.getAsString(source, "type"));
        TypeRegistry.Type<ObjectiveTypes.Parser> objectiveType = ObjectiveTypes.get(type);
        if (objectiveType == null) {
            throw new JsonParseException("Unknown objective type '" + type + "'");
        }
        JsonObject json = context.read(objectiveType.fields(), source, type);
        String objectiveId = GsonHelper.getAsString(json, "id", String.valueOf(index));
        if (!OBJECTIVE_ID.matcher(objectiveId).matches()) {
            throw new JsonParseException("Objective id '" + objectiveId + "' may only contain a-z, 0-9, '_', '.' and '-'");
        }
        int count = parseCount(type, json);
        ObjectiveProperties properties = new ObjectiveProperties(
                objectiveId,
                count,
                GsonHelper.getAsBoolean(json, "optional", false),
                GsonHelper.getAsBoolean(json, "hidden_until_previous", false),
                context.translatableText(json, "title", BookParser.objectiveKey(context.quest(), objectiveId)),
                context.optionalIcon(json, "icon"));
        return objectiveType.parser().parse(context, json, properties);
    }

    /** {@code count}, or the field a type names its target amount with ({@code distance}, {@code levels}, ...). */
    private static int parseCount(String type, JsonObject json) {
        if (json.has("count")) {
            return GsonHelper.getAsInt(json, "count");
        }
        return switch (type) {
            case "travel" -> json.has("distance") ? GsonHelper.getAsInt(json, "distance") : 1;
            case "submit_xp" -> submitXpCount(json);
            case "submit_fluid" -> submitFluidCount(json);
            default -> 1;
        };
    }

    /** {@code levels: 3}, or {@code amount}; {@code levels: true} only makes the amount count levels. */
    private static int submitXpCount(JsonObject json) {
        if (json.has("levels") && json.get("levels").isJsonPrimitive() && json.get("levels").getAsJsonPrimitive().isNumber()) {
            return GsonHelper.getAsInt(json, "levels");
        }
        if (json.has("amount")) {
            return GsonHelper.getAsInt(json, "amount");
        }
        return 1;
    }

    /** Millibuckets: {@code amount: 250}, or whole buckets with {@code buckets: 3}; one bucket by default. */
    private static int submitFluidCount(JsonObject json) {
        if (json.has("amount")) {
            return GsonHelper.getAsInt(json, "amount");
        }
        return GsonHelper.getAsInt(json, "buckets", 1) * SubmitFluidObjective.BUCKET;
    }

    private static String stripNamespace(String type) {
        String lower = type.toLowerCase(Locale.ROOT);
        return lower.startsWith("questlines:") ? lower.substring("questlines:".length()) : lower;
    }
}
