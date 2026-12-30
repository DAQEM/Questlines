package com.daqem.questlines.client.gui.book;

import com.daqem.questlines.client.data.ClientQuestData;
import com.daqem.questlines.network.view.ObjectiveView;
import com.daqem.questlines.network.view.QuestView;

import java.util.List;
import java.util.function.ToIntFunction;

/** How many of a quest's required objectives are done, out of how many; optional objectives are left out. */
record ObjectiveTally(int done, int total) {

    /** The tally of a quest from the progress counts the client has. */
    static ObjectiveTally of(QuestView quest) {
        return of(quest.objectives(), objective -> ClientQuestData.count(quest.id(), objective.id()));
    }

    /** The tally of {@code objectives}, where {@code progress} gives how far each one is. */
    static ObjectiveTally of(List<ObjectiveView> objectives, ToIntFunction<ObjectiveView> progress) {
        int done = 0;
        int total = 0;
        for (ObjectiveView objective : objectives) {
            if (objective.optional()) {
                continue;
            }
            total++;
            if (progress.applyAsInt(objective) >= objective.count()) {
                done++;
            }
        }
        return new ObjectiveTally(done, total);
    }
}
