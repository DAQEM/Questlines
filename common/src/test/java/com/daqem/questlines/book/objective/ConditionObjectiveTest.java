package com.daqem.questlines.book.objective;

import com.daqem.arc.api.condition.ICondition;
import com.daqem.arc.api.condition.IConditionSerializer;
import com.daqem.arc.api.condition.IConditionType;
import com.daqem.arc.data.ActionData;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ConditionObjectiveTest {

    /** An Arc condition that only describes itself; evaluating it needs a live Arc player. */
    private record Described(String description) implements ICondition {
        @Override
        public IConditionType<? extends ICondition> getType() {
            return null;
        }

        @Override
        public IConditionSerializer<? extends ICondition> getSerializer() {
            return null;
        }

        @Override
        public boolean isMet(ActionData actionData) {
            throw new AssertionError("conditions are never evaluated without an Arc player");
        }

        @Override
        public boolean isInverted() {
            return false;
        }

        @Override
        public Component getName() {
            return Component.literal(description);
        }

        @Override
        public Component getDescription(Object... args) {
            return Component.literal(description);
        }

        @Override
        public Component getDescription() {
            return Component.literal(description);
        }
    }

    private static ConditionObjective objective(List<ICondition> conditions) {
        return new ConditionObjective(new ObjectiveProperties("cond", 3, false, null, null), conditions);
    }

    @Test
    void isAStateObjectiveWithAComparatorIcon() {
        ConditionObjective objective = objective(List.of(new Described("Is daytime")));
        assertEquals("questlines:condition", objective.type().toString());
        assertEquals(ObjectiveKind.STATE, objective.kind());
        assertSame(Items.COMPARATOR, objective.displayIcon().item().value());
        assertEquals("Is daytime", objective.displayText().getString(), "one condition describes the objective");
    }

    @Test
    void conditionsAreCopied() {
        List<ICondition> conditions = new ArrayList<>(List.of(new Described("a")));
        ConditionObjective objective = objective(conditions);
        conditions.add(new Described("b"));
        assertEquals(1, objective.conditions().size());
        assertThrows(UnsupportedOperationException.class, () -> objective.conditions().add(new Described("c")));
    }

    @Test
    void nothingToEvaluateNeverPasses() {
        assertNull(ConditionObjective.evaluate(null, List.of()));
        assertFalse(ConditionObjective.areMet(null, List.of()));
        // Without an Arc player there is nothing to evaluate either; the condition is never asked.
        assertNull(ConditionObjective.evaluate(null, List.of(new Described("a"))));
        assertFalse(ConditionObjective.areMet(null, List.of(new Described("a"))));
        assertEquals(0, objective(List.of(new Described("a"))).evaluate(null, null, null));
    }
}
