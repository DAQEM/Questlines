package com.daqem.questlines.engine;

import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.objective.HandIn;
import com.daqem.questlines.book.objective.Objective;
import com.daqem.questlines.book.objective.ObjectiveKind;
import com.daqem.questlines.book.objective.ObjectiveProperties;
import com.daqem.questlines.progress.QuestProgress;
import com.daqem.questlines.support.TestQuests;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.level.material.Fluids;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import static com.daqem.questlines.support.TestQuests.quest;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * {@link HandIns} spreads a hand-in over a live player's objectives, which needs a running server. What runs without
 * one is the guard for an empty hand-in and the simulation that blocks use to see how much they can take.
 */
class HandInsTest {

    private static final HandIn WATER = new HandIn.Fluid(Fluids.WATER);

    /** A hand-in objective that takes any resource. */
    private static final class TakesAnything extends Objective {
        private static final Identifier TYPE = TestQuests.id("takes_anything");

        TakesAnything(String id, int count, boolean optional) {
            super(new ObjectiveProperties(id, count, optional, null, null));
        }

        @Override
        public Identifier type() {
            return TYPE;
        }

        @Override
        public ObjectiveKind kind() {
            return ObjectiveKind.HAND_IN;
        }

        @Override
        public boolean acceptsHandIn(HandIn resource) {
            return true;
        }

        @Override
        protected Component describe() {
            return Component.literal(id);
        }

        @Override
        protected @Nullable ItemStackTemplate defaultIcon() {
            return null;
        }
    }

    @Test
    void anEmptyOrNegativeHandInTakesNothing() {
        assertEquals(0, HandIns.handIn(null, WATER, 0, false, false));
        assertEquals(0, HandIns.handIn(null, WATER, -5, true, true));
    }

    @Test
    void aSimulationFillsSequentialObjectivesInTurn() {
        Quest quest = quest("q").sequential()
                .objective(new TakesAnything("first", 3, false))
                .objective(new TakesAnything("second", 4, false))
                .build();
        QuestProgress progress = new QuestProgress();
        progress.setCount("first", 1);

        assertEquals(6, HandIns.simulate(quest, progress.copy(), WATER, 10, true),
                "2 fill the first objective, which unlocks the second for 4 more");
        assertEquals(5, HandIns.simulate(quest, progress.copy(), WATER, 5, true));
        assertEquals(1, progress.count("first"), "The simulation counts on a copy");
    }

    @Test
    void aSimulationStopsWhereTheQuestWouldComplete() {
        Quest quest = quest("q")
                .objective(new TakesAnything("required", 2, false))
                .objective(new TakesAnything("extra", 5, true))
                .build();

        assertEquals(2, HandIns.simulate(quest, new QuestProgress(), WATER, 10, true),
                "An active quest completes once its required objective is full");
        assertEquals(7, HandIns.simulate(quest, new QuestProgress(), WATER, 10, false),
                "A quest that cannot complete yet keeps taking for its optional objective");
    }
}
