package com.daqem.questlines.engine;

import com.daqem.arc.api.action.IAction;
import com.daqem.arc.api.action.holder.IActionHolder;
import com.daqem.arc.api.player.ArcPlayer;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.objective.EventObjective;
import com.daqem.questlines.book.objective.Objective;
import com.daqem.questlines.integration.arc.ObjectivesHolder;
import com.daqem.questlines.integration.arc.QuestlinesArc;
import com.daqem.questlines.progress.PlayerQuestData;
import com.daqem.questlines.progress.QuestProgress;
import com.daqem.questlines.progress.QuestState;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/**
 * Keeps each player's Arc {@link ObjectivesHolder} in step with the Arc actions their quests listen for, so Arc only
 * reports the events that can still make progress.
 */
public final class ArcHolderSync {

    private ArcHolderSync() {
    }

    /**
     * Replaces the player's objectives holder when the actions it needs changed. Called after every engine change,
     * and on respawn and reload, when Arc rebuilt the player's holders.
     */
    public static void rebuild(ServerPlayer player) {
        if (!(player instanceof ArcPlayer arcPlayer)) {
            return;
        }
        List<IAction> actions = actions(QuestBook.get(), QuestEngine.data(player));
        ObjectivesHolder current = null;
        for (IActionHolder holder : List.copyOf(arcPlayer.arc$getActionHolders())) {
            if (holder.getType() == QuestlinesArc.OBJECTIVES_HOLDER) {
                if (current == null && holder instanceof ObjectivesHolder objectives && sameActions(objectives, actions)) {
                    // Unchanged: keep the holder, so Arc does not rebuild the player's action index.
                    current = objectives;
                    continue;
                }
                arcPlayer.arc$removeActionHolder(holder);
            }
        }
        if (current != null || actions.isEmpty()) {
            return;
        }
        ObjectivesHolder holder = new ObjectivesHolder();
        actions.forEach(holder::addAction);
        arcPlayer.arc$addActionHolder(holder);
    }

    private static boolean sameActions(ObjectivesHolder holder, List<IAction> actions) {
        List<IAction> held = holder.getActions();
        if (held.size() != actions.size()) {
            return false;
        }
        Set<IAction> wanted = Collections.newSetFromMap(new IdentityHashMap<>());
        wanted.addAll(actions);
        for (IAction action : held) {
            if (!wanted.contains(action)) {
                return false;
            }
        }
        return true;
    }

    /**
     * The Arc actions a player's objectives holder needs: the actions of every unfinished, unlocked event objective
     * of a quest that can progress, and the {@code fail_on} actions of active quests. Pure.
     */
    static List<IAction> actions(QuestBook book, PlayerQuestData data) {
        List<IAction> actions = new ArrayList<>();
        for (Quest quest : BookIndex.of(book).holder()) {
            QuestState state = QuestStates.state(book, data, quest);
            if (state == QuestState.ACTIVE && !quest.timing().failActions().isEmpty()) {
                actions.addAll(quest.timing().failActions());
            }
            if (data.isLocked(quest.id()) || !QuestStates.canProgress(quest, state)) {
                continue;
            }
            addEventActions(actions, quest, data.get(quest.id()));
        }
        return actions;
    }

    /** Adds the actions of the quest's unfinished event objectives that are unlocked. */
    private static void addEventActions(List<IAction> actions, Quest quest, QuestProgress progress) {
        List<Objective> objectives = quest.objectives();
        for (int i = 0; i < objectives.size(); i++) {
            Objective objective = objectives.get(i);
            if (objective instanceof EventObjective event
                    && progress.count(objective.id()) < objective.count()
                    && QuestStates.isObjectiveUnlocked(quest, progress, i)) {
                actions.add(event.action());
            }
        }
    }
}
