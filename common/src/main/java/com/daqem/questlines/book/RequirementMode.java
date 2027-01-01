package com.daqem.questlines.book;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.GsonHelper;

import java.util.Locale;

/**
 * How the requirements of a quest are combined: {@link #ALL}, {@link #ANY}, or {@link #atLeast(int)}.
 */
public record RequirementMode(Kind kind, int count) {

    /** Every requirement must be met. */
    public static final RequirementMode ALL = new RequirementMode(Kind.ALL, 0);
    /** At least one requirement must be met. */
    public static final RequirementMode ANY = new RequirementMode(Kind.ANY, 1);

    public static final StreamCodec<FriendlyByteBuf, RequirementMode> STREAM_CODEC = StreamCodec.of(
            (buf, mode) -> {
                buf.writeEnum(mode.kind);
                if (mode.kind == Kind.AT_LEAST) {
                    buf.writeVarInt(mode.count);
                }
            },
            buf -> {
                Kind kind = buf.readEnum(Kind.class);
                return switch (kind) {
                    case ALL -> ALL;
                    case ANY -> ANY;
                    case AT_LEAST -> atLeast(buf.readVarInt());
                };
            }
    );

    public RequirementMode {
        if (kind == Kind.AT_LEAST && count < 1) {
            throw new IllegalArgumentException("'at_least' must be at least 1");
        }
    }

    public static RequirementMode atLeast(int count) {
        if (count < 1) {
            throw new IllegalArgumentException("'at_least' must be at least 1");
        }
        return new RequirementMode(Kind.AT_LEAST, count);
    }

    /** True when {@code met} out of {@code total} requirements satisfies this mode. */
    public boolean isSatisfied(int met, int total) {
        if (total == 0) {
            return true;
        }
        return switch (kind) {
            case ALL -> met >= total;
            case ANY -> met >= 1;
            case AT_LEAST -> met >= count;
        };
    }

    public static RequirementMode parse(String value) {
        String lower = value.toLowerCase(Locale.ROOT).trim();
        if (lower.equals("all")) {
            return ALL;
        }
        if (lower.equals("any")) {
            return ANY;
        }
        if (lower.startsWith("at_least:")) {
            int n = parseCount(lower.substring("at_least:".length()).trim());
            return atLeast(n);
        }
        throw new JsonParseException("Unknown requirement_mode '" + value + "' (expected 'all', 'any' or 'at_least:N')");
    }

    public static RequirementMode parse(JsonElement element, JsonObject parent) {
        if (element.isJsonPrimitive()) {
            String raw = element.getAsString();
            if (raw.equalsIgnoreCase("at_least")) {
                if (!parent.has("requirement_count")) {
                    throw new JsonParseException("requirement_mode 'at_least' needs 'requirement_count' or {\"at_least\": N}");
                }
                return atLeast(parsePositive(GsonHelper.getAsInt(parent, "requirement_count")));
            }
            return parse(raw);
        }
        if (element.isJsonObject()) {
            JsonObject obj = element.getAsJsonObject();
            if (obj.has("at_least")) {
                return atLeast(parsePositive(GsonHelper.getAsInt(obj, "at_least")));
            }
            if (obj.has("type") && GsonHelper.getAsString(obj, "type").equalsIgnoreCase("at_least")) {
                return atLeast(parsePositive(GsonHelper.getAsInt(obj, "count")));
            }
        }
        throw new JsonParseException("Invalid requirement_mode: " + element);
    }

    private static int parseCount(String text) {
        try {
            return parsePositive(Integer.parseInt(text));
        } catch (NumberFormatException e) {
            throw new JsonParseException("Invalid at_least count '" + text + "'");
        }
    }

    private static int parsePositive(int value) {
        if (value < 1) {
            throw new JsonParseException("'at_least' must be at least 1, got " + value);
        }
        return value;
    }

    public String getSerializedName() {
        return switch (kind) {
            case ALL -> "all";
            case ANY -> "any";
            case AT_LEAST -> "at_least:" + count;
        };
    }

    public enum Kind {
        ALL,
        ANY,
        AT_LEAST
    }
}
