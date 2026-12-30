package com.daqem.questlines.client.gui.book;

import com.daqem.questlines.client.data.ClientQuestData;
import com.daqem.questlines.client.gui.Theme;
import com.daqem.questlines.network.view.ObjectiveView;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.network.view.RewardView;
import com.daqem.questlines.progress.QuestState;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayList;
import java.util.List;

/** What the narrator reads for quests in the book: a short line while moving around, and the details once opened. */
final class BookNarration {

    private BookNarration() {
    }

    /** Title, state and progress, for example "Gather wood, In progress, 1 of 3 objectives done". */
    static Component node(QuestView quest) {
        QuestState state = ClientQuestData.state(quest.id());
        List<Component> parts = new ArrayList<>();
        parts.add(quest.title());
        boolean claimable = state == QuestState.COMPLETED && !quest.autoClaim();
        parts.add(Component.translatable(claimable ? "questlines.screen.filter.claimable" : Theme.stateKey(state)));
        if (state == QuestState.ACTIVE && !quest.detailsHidden()) {
            ObjectiveTally tally = ObjectiveTally.of(quest);
            if (tally.total() > 0) {
                parts.add(Component.translatable("questlines.narration.progress", tally.done(), tally.total()));
            }
        }
        if (quest.optional()) {
            parts.add(Component.translatable("questlines.screen.optional"));
        }
        return join(parts);
    }

    /** The node line followed by every objective with its count and every reward. */
    static Component details(QuestView quest) {
        List<Component> parts = new ArrayList<>();
        parts.add(node(quest));
        if (!quest.detailsHidden()) {
            for (ObjectiveView objective : quest.objectives()) {
                int count = Math.min(ClientQuestData.count(quest.id(), objective.id()), objective.count());
                boolean done = count >= objective.count();
                parts.add(Component.translatable(done ? "questlines.narration.objective_done" : "questlines.narration.objective",
                        objective.text(), count, objective.count()));
            }
        }
        for (RewardView reward : quest.rewards()) {
            parts.add(Component.translatable("questlines.narration.reward", reward.text()));
        }
        return join(parts);
    }

    private static Component join(List<Component> parts) {
        MutableComponent text = Component.empty();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) {
                text.append(CommonComponents.NARRATION_SEPARATOR);
            }
            text.append(parts.get(i));
        }
        return text;
    }
}
