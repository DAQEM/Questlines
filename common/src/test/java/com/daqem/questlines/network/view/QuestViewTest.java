package com.daqem.questlines.network.view;

import com.daqem.questlines.book.ObjectiveOrder;
import com.daqem.questlines.book.ProgressScope;
import com.daqem.questlines.book.QuestShape;
import com.daqem.questlines.book.RequirementMode;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link QuestView}'s builder: its defaults, and that changing one component keeps the others. */
class QuestViewTest {

    private static final Identifier ID = Identifier.fromNamespaceAndPath("test", "line/a");
    private static final Identifier LINE = Identifier.fromNamespaceAndPath("test", "line");

    @Test
    void aBuiltViewHasOnlyItsIdQuestlineAndTitle() {
        QuestView view = QuestView.builder(ID, LINE, Component.literal("A")).build();
        assertEquals(new QuestView(ID, LINE, Component.literal("A"), Component.empty(), List.of(), List.of(), Optional.empty(),
                0, 0, 1, QuestShape.CIRCLE, List.of(), RequirementMode.ALL, ObjectiveOrder.ANY, false, false, false,
                List.of(), List.of(), List.of(), ProgressScope.PLAYER, List.of()), view);
    }

    @Test
    void withPositionKeepsEveryOtherComponent() {
        QuestView view = QuestView.builder(ID, LINE, Component.literal("A")).subtitle(Component.literal("sub"))
                .position(1, 2).size(2).shape(QuestShape.HEXAGON).optional(true).detailsHidden(true).autoClaim(true)
                .tags(List.of("tag")).scope(ProgressScope.TEAM).build();
        QuestView moved = view.withPosition(5, -3);
        assertEquals(5, moved.x());
        assertEquals(-3, moved.y());
        assertEquals(view, moved.toBuilder().position(1, 2).build());
        assertTrue(moved.optional() && moved.detailsHidden() && moved.autoClaim());
    }

    @Test
    void booleanFlagsAreSetByName() {
        QuestView view = QuestView.builder(ID, LINE, Component.literal("A")).autoClaim(true).build();
        assertTrue(view.autoClaim());
        assertFalse(view.optional());
        assertFalse(view.detailsHidden());
    }
}
