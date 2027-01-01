package com.daqem.questlines.client.gui.book;

import com.daqem.questlines.book.QuestShape;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.network.view.QuestlineView;
import com.daqem.questlines.progress.QuestState;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WhatsNextTest {

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("test", path);
    }

    private static QuestlineView line(String path, int order) {
        return new QuestlineView(id(path), Component.literal(path), List.of(), Optional.empty(), order, Optional.empty(), Optional.empty());
    }

    private static QuestView quest(String path, Identifier line, float x, boolean optional, boolean autoClaim) {
        return QuestView.builder(id(path), line, Component.literal(path)).position(x, 0).shape(QuestShape.SQUARE)
                .optional(optional).autoClaim(autoClaim).build();
    }

    private QuestlineView first;
    private QuestlineView second;

    @BeforeEach
    void lines() {
        first = line("first", 0);
        second = line("second", 1);
    }
    private final Map<Identifier, List<QuestView>> byLine = new HashMap<>();
    private final Map<Identifier, QuestState> states = new HashMap<>();
    private final Map<Identifier, Float> progress = new HashMap<>();

    private QuestView add(String path, QuestlineView line, float x, QuestState state, float done, boolean optional, boolean autoClaim) {
        QuestView quest = quest(path, line.id(), x, optional, autoClaim);
        byLine.computeIfAbsent(line.id(), key -> new ArrayList<>()).add(quest);
        states.put(quest.id(), state);
        progress.put(quest.id(), done);
        return quest;
    }

    private List<WhatsNext.Section> build(List<Identifier> recent, Set<Identifier> fresh) {
        // Questlines arrive sorted, as ClientQuestData keeps them.
        return WhatsNext.build(List.of(first, second), List.of(), line -> byLine.getOrDefault(line, List.of()),
                states::get, quest -> progress.get(quest.id()), recent, fresh::contains);
    }

    private static List<String> ids(WhatsNext.Section section) {
        return section.quests().stream().map(quest -> quest.id().getPath()).toList();
    }

    @Test
    void sortsQuestsIntoSectionsWithoutDuplicates() {
        // Book order: questline first, then position, so claim_a (first line) comes before claim_b.
        add("claim_b", second, 0, QuestState.COMPLETED, 1, false, false);
        add("claim_a", first, 5, QuestState.COMPLETED, 1, false, false);
        add("auto_done", first, 6, QuestState.COMPLETED, 1, false, true);
        add("half", first, 1, QuestState.ACTIVE, 0.5F, false, false);
        add("nearly", second, 1, QuestState.ACTIVE, 0.9F, false, false);
        add("started", first, 2, QuestState.ACTIVE, 0.2F, false, false);
        add("fresh", second, 3, QuestState.AVAILABLE, 0, false, false);
        add("side", first, 3, QuestState.AVAILABLE, 0, true, false);
        add("main", first, 4, QuestState.ACTIVE, 0, false, false);
        add("locked", first, 7, QuestState.LOCKED, 0, false, false);

        List<WhatsNext.Section> sections = build(List.of(id("nearly"), id("started")), Set.of(id("fresh")));
        assertEquals(List.of(WhatsNext.Kind.CLAIMABLE, WhatsNext.Kind.ALMOST_DONE, WhatsNext.Kind.CONTINUE, WhatsNext.Kind.NEW,
                WhatsNext.Kind.UP_NEXT), sections.stream().map(WhatsNext.Section::kind).toList());
        assertEquals(List.of("claim_a", "claim_b"), ids(sections.get(0)));
        assertEquals(List.of("nearly", "half"), ids(sections.get(1)));
        // "nearly" is already listed as almost done.
        assertEquals(List.of("started"), ids(sections.get(2)));
        assertEquals(List.of("fresh"), ids(sections.get(3)));
        // Required before optional.
        assertEquals(List.of("main", "side"), ids(sections.get(4)));
    }

    @Test
    void sectionsAreCapped() {
        for (int i = 0; i < 20; i++) {
            add("q" + i, first, i, QuestState.AVAILABLE, 0, false, false);
        }
        List<WhatsNext.Section> sections = build(List.of(), Set.of());
        assertEquals(1, sections.size());
        assertEquals(WhatsNext.Kind.UP_NEXT.limit, sections.getFirst().quests().size());
        assertEquals("q0", sections.getFirst().quests().getFirst().id().getPath());
    }

    @Test
    void summaryCountsRequiredQuestsAndStates() {
        add("a", first, 0, QuestState.CLAIMED, 1, false, false);
        add("b", first, 1, QuestState.COMPLETED, 1, false, false);
        add("c", first, 2, QuestState.ACTIVE, 0.5F, false, false);
        add("d", first, 3, QuestState.AVAILABLE, 0, true, false);
        add("e", first, 4, QuestState.LOCKED, 0, false, false);
        WhatsNext.Summary summary = WhatsNext.summary(byLine.get(first.id()), states::get);
        assertEquals(new WhatsNext.Summary(2, 4, 1, 1, 1), summary);
    }

    @Test
    void emptyBookHasNoSections() {
        assertEquals(List.of(), build(List.of(), Set.of()));
    }
}
