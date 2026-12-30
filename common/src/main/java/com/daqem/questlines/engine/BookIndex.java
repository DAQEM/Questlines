package com.daqem.questlines.engine;

import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.objective.EventObjective;
import com.daqem.questlines.book.objective.Objective;
import com.daqem.questlines.book.objective.ObjectiveKind;
import com.daqem.questlines.book.objective.StateTrigger;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The quests of the loaded book that the engine's frequent work looks at, so that work follows these rather than the
 * size of the book. Built once per loaded book.
 *
 * @param triggers the triggers of each quest's state objectives, for quests that have any
 * @param timed    quests with a time limit, availability window, repeat or {@code fail_on}
 * @param scanned  quests a state check tick looks at: those with unlock conditions or state objectives, in book order
 * @param holder   quests that can put actions in the objectives holder: those with event objectives or fail_on actions
 */
record BookIndex(QuestBook book, Map<Identifier, Set<StateTrigger>> triggers, List<Quest> timed, List<Quest> scanned,
                 List<Quest> holder) {

    private static @Nullable BookIndex current;

    /** The index of {@code book}, built when the book is not the one indexed last. */
    static BookIndex of(QuestBook book) {
        BookIndex index = current;
        if (index == null || index.book != book) {
            index = build(book);
            current = index;
        }
        return index;
    }

    static void clear() {
        current = null;
    }

    private static BookIndex build(QuestBook book) {
        Map<Identifier, Set<StateTrigger>> triggers = new HashMap<>();
        for (Quest quest : book.quests()) {
            Set<StateTrigger> set = stateTriggers(quest);
            if (!set.isEmpty()) {
                triggers.put(quest.id(), set);
            }
        }
        List<Quest> timed = book.quests().stream().filter(quest -> !quest.timing().isNone()).toList();
        List<Quest> scanned = book.quests().stream()
                .filter(quest -> !quest.conditions().isEmpty() || triggers.containsKey(quest.id())).toList();
        List<Quest> holder = book.quests().stream()
                .filter(quest -> !quest.timing().failActions().isEmpty()
                        || quest.objectives().stream().anyMatch(objective -> objective instanceof EventObjective))
                .toList();
        return new BookIndex(book, triggers, timed, scanned, holder);
    }

    /** The triggers of a quest's state objectives; a state objective without triggers listens to the poll. */
    private static Set<StateTrigger> stateTriggers(Quest quest) {
        EnumSet<StateTrigger> set = EnumSet.noneOf(StateTrigger.class);
        for (Objective objective : quest.objectives()) {
            if (objective.kind() == ObjectiveKind.STATE) {
                Set<StateTrigger> own = objective.triggers();
                set.addAll(own == null || own.isEmpty() ? EnumSet.of(StateTrigger.POLL) : own);
            }
        }
        return set;
    }
}
