package com.daqem.questlines.engine;

import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.objective.ObjectiveKind;
import com.daqem.questlines.book.objective.StateTrigger;
import com.daqem.questlines.progress.PlayerQuestData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * State check ticks: re-checking unlock conditions and {@link ObjectiveKind#STATE} objectives, on the poll interval
 * and when a {@link StateTrigger} reports a change.
 */
final class StateChecks {

    private static final Map<UUID, EnumSet<StateTrigger>> DIRTY = new HashMap<>();
    /** Event-driven re-checks are batched to at most one per this many ticks. */
    private static final int EVENT_CHECK_TICKS = 5;

    private StateChecks() {
    }

    static void forget(UUID player) {
        DIRTY.remove(player);
    }

    static void clear() {
        DIRTY.clear();
    }

    /** Records a change that may affect state objectives, re-checked within {@link #EVENT_CHECK_TICKS} ticks. */
    static void changed(ServerPlayer player, StateTrigger trigger) {
        DIRTY.computeIfAbsent(player.getUUID(), uuid -> EnumSet.noneOf(StateTrigger.class)).add(trigger);
    }

    /** The triggers recorded for the player since their last event check, if this tick is one; otherwise null. */
    static @Nullable Set<StateTrigger> takeDirty(ServerPlayer player) {
        return (player.tickCount + (player.getId() & 3)) % EVENT_CHECK_TICKS == 0 ? DIRTY.remove(player.getUUID()) : null;
    }

    /** What a state check tick does with the quests {@link #scan} picks. */
    interface Visitor {
        /** The quest's graph requirements are met but its unlock conditions are not known to be: check them. */
        void conditions(Quest quest);

        /** The quest can progress and has state objectives listening for this tick's triggers: re-evaluate them. */
        void state(Quest quest);
    }

    /**
     * The quest loop of a state check tick. Only quests with unlock conditions or state objectives are looked at, so
     * the cost follows those rather than the size of the book. Pure apart from the visitor.
     */
    static void scan(QuestBook book, PlayerQuestData data, boolean poll, @Nullable Set<StateTrigger> dirty,
                     Visitor visitor) {
        BookIndex index = BookIndex.of(book);
        Map<Identifier, Set<StateTrigger>> byQuest = index.triggers();
        for (Quest quest : index.scanned()) {
            if (poll && !quest.conditions().isEmpty() && !data.isConditionsMet(quest.id())
                    && !data.get(quest.id()).isCompleted() && QuestStates.areGraphRequirementsMet(book, data, quest)) {
                visitor.conditions(quest);
            }
            Set<StateTrigger> wanted = byQuest.get(quest.id());
            if (wanted == null || !(poll && wanted.contains(StateTrigger.POLL)
                    || dirty != null && !Collections.disjoint(wanted, dirty))) {
                continue;
            }
            if (!QuestStates.canProgress(book, data, quest)) {
                continue;
            }
            visitor.state(quest);
        }
    }

    /** Runs the checks of a tick, starting a {@link QuestUpdate} only once something needs one. */
    static final class Checks implements Visitor {
        private final ServerPlayer player;
        private final QuestBook book;
        private final PlayerQuestData data;
        private @Nullable QuestUpdate update;

        Checks(ServerPlayer player, QuestBook book, PlayerQuestData data) {
            this.player = player;
            this.book = book;
            this.data = data;
        }

        QuestUpdate update() {
            if (update == null) {
                update = new QuestUpdate(player, book, data);
            }
            return update;
        }

        /** Sends what the checks changed, if any of them started an update. */
        void finish() {
            if (update != null) {
                update.finish();
            }
        }

        @Override
        public void conditions(Quest quest) {
            Progression.checkConditionUnlock(update(), quest, true);
        }

        @Override
        public void state(Quest quest) {
            QuestUpdate update = update();
            Progression.evaluateState(update, quest);
            Progression.checkCompletion(update, quest);
        }
    }
}
