package com.daqem.questlines.book.reward;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import net.minecraft.util.GsonHelper;

import java.util.Locale;

/**
 * Who receives a reward of a team or server quest ({@code reward_scope}). On personal quests every scope behaves like
 * {@link Kind#MEMBER}, because the player is the only contributor.
 *
 * <ul>
 *     <li>{@code member} (default): every member who claims the quest.</li>
 *     <li>{@code contributors}: only members who added progress this round.</li>
 *     <li>{@code once}: the first member to claim; the team or server gets it once per round.</li>
 *     <li>{@code top} with {@code top: N}: the N players who contributed most this round.</li>
 * </ul>
 */
public record RewardScope(Kind kind, int top) {

    public static final RewardScope MEMBER = new RewardScope(Kind.MEMBER, 0);

    public enum Kind { MEMBER, CONTRIBUTORS, ONCE, TOP }

    public RewardScope {
        if (kind == Kind.TOP && top < 1) {
            throw new IllegalArgumentException("'top' must be at least 1");
        }
    }

    public static RewardScope parse(JsonObject json) {
        if (!json.has("reward_scope")) {
            return MEMBER;
        }
        String value = GsonHelper.getAsString(json, "reward_scope").trim().toLowerCase(Locale.ROOT);
        return switch (value) {
            case "member", "each", "everyone" -> MEMBER;
            case "contributors" -> new RewardScope(Kind.CONTRIBUTORS, 0);
            case "once" -> new RewardScope(Kind.ONCE, 0);
            case "top" -> {
                int top = GsonHelper.getAsInt(json, "top", 1);
                if (top < 1) {
                    throw new JsonParseException("'top' must be at least 1");
                }
                yield new RewardScope(Kind.TOP, top);
            }
            default -> throw new JsonParseException("'reward_scope' must be member, contributors, once or top, not '" + value + "'");
        };
    }

    public boolean isMember() {
        return kind == Kind.MEMBER;
    }
}
