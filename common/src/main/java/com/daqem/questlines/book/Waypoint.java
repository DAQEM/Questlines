package com.daqem.questlines.book;

import com.daqem.questlines.book.parse.ParseContext;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.GsonHelper;
import org.jetbrains.annotations.Nullable;

/**
 * A place a quest points the player to. Written in a quest file as {@code waypoint: [x, y, z]} or
 * {@code waypoint: {pos: [x, y, z], dimension: minecraft:the_nether, name: "Old Mine"}}; the string {@code "x y z"} works
 * too. The quest book shows it with
 * the distance, a copy button and a share button.
 *
 * @param dimension null when the waypoint is valid in any dimension (shown without a dimension name)
 * @param name      null to show only the coordinates
 */
public record Waypoint(int x, int y, int z, @Nullable Identifier dimension, @Nullable Component name) {

    public static Waypoint parse(ParseContext context, JsonElement element) {
        if (element.isJsonArray()) {
            int[] pos = position(element.getAsJsonArray());
            return new Waypoint(pos[0], pos[1], pos[2], null, null);
        }
        if (element.isJsonPrimitive()) {
            // "x y z" or "x, y, z", as typed in the editor's text field or copied from the F3 screen.
            String[] parts = element.getAsString().trim().split("[\\s,]+");
            JsonArray array = new JsonArray();
            for (String part : parts) {
                try {
                    array.add(Double.parseDouble(part));
                } catch (NumberFormatException e) {
                    throw new JsonParseException("'waypoint' coordinates must be numbers, got '" + part + "'");
                }
            }
            int[] pos = position(array);
            return new Waypoint(pos[0], pos[1], pos[2], null, null);
        }
        if (!element.isJsonObject()) {
            throw new JsonParseException("'waypoint' must be [x, y, z] or an object with 'pos'");
        }
        JsonObject json = element.getAsJsonObject();
        int[] pos;
        if (json.has("pos")) {
            pos = position(GsonHelper.getAsJsonArray(json, "pos"));
        } else if (json.has("x") && json.has("y") && json.has("z")) {
            pos = new int[]{GsonHelper.getAsInt(json, "x"), GsonHelper.getAsInt(json, "y"), GsonHelper.getAsInt(json, "z")};
        } else {
            throw new JsonParseException("'waypoint' needs 'pos: [x, y, z]'");
        }
        Identifier dimension = json.has("dimension") ? Identifier.parse(GsonHelper.getAsString(json, "dimension")) : null;
        return new Waypoint(pos[0], pos[1], pos[2], dimension, context.optionalText(json, "name"));
    }

    private static int[] position(JsonArray array) {
        if (array.size() != 3) {
            throw new JsonParseException("A waypoint position needs exactly three numbers [x, y, z]");
        }
        return new int[]{
                (int) Math.floor(array.get(0).getAsDouble()),
                (int) Math.floor(array.get(1).getAsDouble()),
                (int) Math.floor(array.get(2).getAsDouble())
        };
    }

    /** {@code x y z}, the format teleport commands and most waypoint mods accept. */
    public String coordinates() {
        return coordinates(x, y, z);
    }

    /** The position as {@code x y z}; see {@link #coordinates()}. */
    public static String coordinates(int x, int y, int z) {
        return x + " " + y + " " + z;
    }
}
