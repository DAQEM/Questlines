package com.daqem.questlines.client.data;

import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.progress.QuestState;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Notices questlines turning complete while the player is online, so the client can celebrate them. Questlines seen
 * for the first time (the sync after joining, a reload adding one) only set the baseline and never trigger. Whether a
 * questline is complete comes from the server, see {@link com.daqem.questlines.network.view.QuestlineView#completed()}.
 */
public final class QuestlineCompletion {

    private final Map<Identifier, Boolean> known = new HashMap<>();

    /**
     * Takes the completion of every questline now and returns the ones that just went from incomplete to complete.
     * Questlines missing from {@code current} are forgotten.
     */
    public List<Identifier> update(Map<Identifier, Boolean> current) {
        List<Identifier> completed = new ArrayList<>();
        for (Map.Entry<Identifier, Boolean> entry : current.entrySet()) {
            Boolean before = known.put(entry.getKey(), entry.getValue());
            if (Boolean.FALSE.equals(before) && entry.getValue()) {
                completed.add(entry.getKey());
            }
        }
        known.keySet().retainAll(current.keySet());
        return completed;
    }

    /**
     * The quests a questline needs to be complete, as the server counts them in
     * {@code QuestStates.isQuestlineCompleted}: optional quests and quests excluded by an exclusive group don't count.
     * Zero for a questline of only optional quests, which is complete once any of them is.
     */
    public static int requiredQuests(List<QuestView> quests, Function<Identifier, QuestState> state) {
        int required = 0;
        for (QuestView quest : quests) {
            if (!quest.optional() && state.apply(quest.id()) != QuestState.EXCLUDED) {
                required++;
            }
        }
        return required;
    }
}
