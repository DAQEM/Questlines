package com.daqem.questlines.book;

import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.Objects;

/**
 * A single dependency of a quest: another quest, a whole questline, or one objective of another quest,
 * required to be either completed or started.
 *
 * @param kind      what the requirement points to
 * @param target    quest id (for {@link Kind#QUEST} and {@link Kind#OBJECTIVE}) or questline id (for {@link Kind#QUESTLINE})
 * @param objective objective id when {@code kind == OBJECTIVE}, null otherwise
 * @param state     whether the target must be completed or merely started
 */
public record Requirement(Kind kind, Identifier target, @Nullable String objective, State state) {

    public Requirement {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(state, "state");
        if (kind == Kind.OBJECTIVE && (objective == null || objective.isEmpty())) {
            throw new IllegalArgumentException("Objective requirement needs an objective id");
        }
        if (kind != Kind.OBJECTIVE && objective != null) {
            throw new IllegalArgumentException("Only objective requirements may have an objective id");
        }
    }

    public static Requirement quest(Identifier questId) {
        return new Requirement(Kind.QUEST, questId, null, State.COMPLETED);
    }

    public static Requirement quest(Identifier questId, State state) {
        return new Requirement(Kind.QUEST, questId, null, state);
    }

    public static Requirement questline(Identifier questlineId, State state) {
        return new Requirement(Kind.QUESTLINE, questlineId, null, state);
    }

    public static Requirement objective(Identifier questId, String objectiveId, State state) {
        return new Requirement(Kind.OBJECTIVE, questId, objectiveId, state);
    }

    public String describe() {
        String ref = switch (kind) {
            case QUEST -> target.toString();
            case QUESTLINE -> "@" + target;
            case OBJECTIVE -> target + "#" + objective;
        };
        return state == State.STARTED ? ref + " (started)" : ref;
    }

    public enum Kind {
        QUEST,
        QUESTLINE,
        OBJECTIVE
    }

    public enum State {
        /** The target quest, questline or objective must be completed. */
        COMPLETED,
        /** The target quest, questline or objective must have progress (or be completed). */
        STARTED;

        /** Reads the state of a requirement from {@code field}; see {@link BookEnums#parse}. */
        public static State parse(String field, String value) {
            return BookEnums.parse(values(), field, value);
        }

        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }
}
