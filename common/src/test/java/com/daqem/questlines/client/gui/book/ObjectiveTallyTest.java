package com.daqem.questlines.client.gui.book;

import com.daqem.questlines.book.objective.ObjectiveKind;
import com.daqem.questlines.network.view.ObjectiveView;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ObjectiveTallyTest {

    private static ObjectiveView objective(String id, int count, boolean optional) {
        return new ObjectiveView(id, Component.literal(id), Optional.empty(), count, ObjectiveKind.EVENT, optional);
    }

    private static ObjectiveTally tally(List<ObjectiveView> objectives, Map<String, Integer> counts) {
        return ObjectiveTally.of(objectives, objective -> counts.getOrDefault(objective.id(), 0));
    }

    @Test
    void countsRequiredObjectivesThatReachedTheirCount() {
        List<ObjectiveView> objectives = List.of(objective("logs", 3, false), objective("planks", 4, false), objective("sticks", 2, false));
        assertEquals(new ObjectiveTally(2, 3), tally(objectives, Map.of("logs", 3, "planks", 9, "sticks", 1)));
    }

    @Test
    void leavesOptionalObjectivesOut() {
        List<ObjectiveView> objectives = List.of(objective("logs", 3, false), objective("bonus", 1, true));
        assertEquals(new ObjectiveTally(0, 1), tally(objectives, Map.of("bonus", 1)));
    }

    @Test
    void isEmptyWithoutRequiredObjectives() {
        assertEquals(new ObjectiveTally(0, 0), tally(List.of(objective("bonus", 1, true)), Map.of()));
        assertEquals(new ObjectiveTally(0, 0), tally(List.of(), Map.of()));
    }
}
