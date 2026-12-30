package com.daqem.questlines.book.parse;

import com.daqem.questlines.book.BookProblem;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.Requirement;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Finds and breaks requirement cycles. A cycle would keep its quests locked forever, so each one is broken by
 * dropping one requirement, chosen predictably (the one held by the alphabetically last quest in the cycle), and
 * reported. A questline requirement depends on the quests of that questline.
 */
final class RequirementCycles {

    private final Map<Identifier, Quest> quests;
    private final Map<Identifier, List<Quest>> questsByLine;
    private final List<BookProblem> problems;

    /** {@code quests} is updated in place as cycles are broken. */
    RequirementCycles(Map<Identifier, Quest> quests, Map<Identifier, List<Quest>> questsByLine, List<BookProblem> problems) {
        this.quests = quests;
        this.questsByLine = questsByLine;
        this.problems = problems;
    }

    void breakAll() {
        List<Identifier> cycle;
        while ((cycle = findCycle()) != null) {
            breakCycle(cycle);
        }
    }

    /**
     * Finds one requirement cycle, or null. Visits quests and their requirements in sorted order so the result does
     * not depend on file loading order. The returned list is ordered so that each quest requires the next one, and the
     * last requires the first.
     */
    private @Nullable List<Identifier> findCycle() {
        Map<Identifier, Integer> state = new HashMap<>();
        for (Identifier id : sorted(quests.keySet())) {
            List<Identifier> cycle = findCycle(id, state, new ArrayList<>());
            if (cycle != null) {
                return cycle;
            }
        }
        return null;
    }

    /** Depth-first search; {@code state} is 1 for quests on the current path and 2 for finished ones. */
    private @Nullable List<Identifier> findCycle(Identifier id, Map<Identifier, Integer> state, List<Identifier> stack) {
        Integer current = state.get(id);
        if (current != null) {
            return current == 1 ? List.copyOf(stack.subList(stack.indexOf(id), stack.size())) : null;
        }
        state.put(id, 1);
        stack.add(id);
        Quest quest = quests.get(id);
        if (quest != null) {
            for (Identifier required : dependencyTargets(quest)) {
                List<Identifier> cycle = findCycle(required, state, stack);
                if (cycle != null) {
                    return cycle;
                }
            }
        }
        stack.removeLast();
        state.put(id, 2);
        return null;
    }

    private List<Identifier> dependencyTargets(Quest quest) {
        Set<Identifier> targets = new LinkedHashSet<>();
        for (Requirement req : quest.requires()) {
            if (req.kind() == Requirement.Kind.QUESTLINE) {
                for (Quest member : questlineDependencyMembers(req)) {
                    targets.add(member.id());
                }
            } else {
                targets.add(req.target());
            }
        }
        return sorted(targets);
    }

    /** The quests a questline requirement waits for: all of them when started, else the non-optional ones if any. */
    private List<Quest> questlineDependencyMembers(Requirement req) {
        List<Quest> members = questsByLine.getOrDefault(req.target(), List.of());
        if (req.state() == Requirement.State.STARTED) {
            return members;
        }
        List<Quest> required = members.stream().filter(q -> !q.optional()).toList();
        return required.isEmpty() ? members : required;
    }

    private void breakCycle(List<Identifier> cycle) {
        int index = 0;
        for (int i = 1; i < cycle.size(); i++) {
            if (cycle.get(i).toString().compareTo(cycle.get(index).toString()) > 0) {
                index = i;
            }
        }
        Identifier holder = cycle.get(index);
        Identifier dropped = cycle.get((index + 1) % cycle.size());
        Quest quest = quests.get(holder);
        Quest droppedQuest = quests.get(dropped);
        List<Requirement> kept = new ArrayList<>();
        for (Requirement req : quest.requires()) {
            if (!producesEdge(req, dropped, droppedQuest)) {
                kept.add(req);
            }
        }
        quests.put(holder, BookValidator.withRequires(quest, kept));

        List<String> loop = new ArrayList<>();
        cycle.forEach(id -> loop.add(id.toString()));
        loop.add(cycle.getFirst().toString());
        problems.add(new BookProblem(holder, true, "Requirement cycle " + String.join(" -> ", loop)
                + " (each quest requires the next); ignoring the requirement of " + holder + " on " + dropped
                + " so the quests can unlock", "requires"));
    }

    /** Whether {@code req} makes its quest depend on {@code dropped}. */
    private boolean producesEdge(Requirement req, Identifier dropped, @Nullable Quest droppedQuest) {
        if (req.kind() == Requirement.Kind.QUESTLINE) {
            if (droppedQuest == null || !req.target().equals(droppedQuest.questline())) {
                return false;
            }
            return questlineDependencyMembers(req).contains(droppedQuest);
        }
        return req.target().equals(dropped);
    }

    private static List<Identifier> sorted(Collection<Identifier> ids) {
        List<Identifier> list = new ArrayList<>(ids);
        list.sort(Comparator.comparing(Identifier::toString));
        return list;
    }
}
