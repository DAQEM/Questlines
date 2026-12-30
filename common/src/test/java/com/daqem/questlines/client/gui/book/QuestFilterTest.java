package com.daqem.questlines.client.gui.book;

import com.daqem.questlines.book.QuestShape;
import com.daqem.questlines.book.objective.ObjectiveKind;
import com.daqem.questlines.network.view.ObjectiveView;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.progress.QuestState;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuestFilterTest {

    private static final Identifier LINE = Identifier.fromNamespaceAndPath("test", "line");

    private static QuestView quest(String path, float x, float y, boolean autoClaim, List<String> tags, String objective) {
        return QuestView.builder(Identifier.fromNamespaceAndPath("test", path), LINE, Component.literal(path.replace('_', ' ')))
                .position(x, y).shape(QuestShape.SQUARE).autoClaim(autoClaim).tags(tags)
                .objectives(List.of(new ObjectiveView("o", Component.literal(objective), Optional.empty(), 1, ObjectiveKind.EVENT, false)))
                .build();
    }

    private static QuestView quest(String path, float x) {
        return quest(path, x, 0, false, List.of(), "do something");
    }

    @Test
    void categoriesFollowStateAndProgress() {
        QuestView manual = quest("manual", 0);
        QuestView auto = quest("auto", 0, 0, true, List.of(), "x");
        assertEquals(QuestFilter.Category.AVAILABLE, QuestFilter.Category.of(manual, QuestState.AVAILABLE, 0));
        assertEquals(QuestFilter.Category.AVAILABLE, QuestFilter.Category.of(manual, QuestState.ACTIVE, 0));
        assertEquals(QuestFilter.Category.IN_PROGRESS, QuestFilter.Category.of(manual, QuestState.ACTIVE, 0.25F));
        assertEquals(QuestFilter.Category.CLAIMABLE, QuestFilter.Category.of(manual, QuestState.COMPLETED, 1));
        assertEquals(QuestFilter.Category.COMPLETED, QuestFilter.Category.of(auto, QuestState.COMPLETED, 1));
        assertEquals(QuestFilter.Category.COMPLETED, QuestFilter.Category.of(manual, QuestState.CLAIMED, 1));
        assertNull(QuestFilter.Category.of(manual, QuestState.LOCKED, 0));
        assertNull(QuestFilter.Category.of(manual, QuestState.FAILED, 0));
        assertNull(QuestFilter.Category.of(manual, QuestState.EXCLUDED, 0));
    }

    @Test
    void emptyFilterMatchesEverything() {
        assertFalse(QuestFilter.NONE.active());
        assertTrue(QuestFilter.NONE.matches(quest("locked", 0), QuestState.LOCKED, 0));
    }

    @Test
    void stateChipsCombineAsUnion() {
        QuestFilter filter = new QuestFilter(EnumSet.of(QuestFilter.Category.CLAIMABLE, QuestFilter.Category.IN_PROGRESS), "");
        QuestView quest = quest("a", 0);
        assertTrue(filter.active());
        assertTrue(filter.matches(quest, QuestState.COMPLETED, 1));
        assertTrue(filter.matches(quest, QuestState.ACTIVE, 0.5F));
        assertFalse(filter.matches(quest, QuestState.ACTIVE, 0));
        assertFalse(filter.matches(quest, QuestState.LOCKED, 0));
    }

    @Test
    void searchLooksAtTitleIdTagsAndObjectives() {
        QuestView quest = quest("iron_age", 0, 0, false, List.of("mining"), "Mine 10 Deepslate");
        assertTrue(new QuestFilter(Set.of(), "  Iron Age ").matches(quest, QuestState.LOCKED, 0));
        assertTrue(new QuestFilter(Set.of(), "test:iron").matches(quest, QuestState.LOCKED, 0));
        assertTrue(new QuestFilter(Set.of(), "deepslate").matches(quest, QuestState.LOCKED, 0));
        assertTrue(new QuestFilter(Set.of(), "#min").matches(quest, QuestState.LOCKED, 0));
        assertFalse(new QuestFilter(Set.of(), "#iron").matches(quest, QuestState.LOCKED, 0));
        assertFalse(new QuestFilter(Set.of(), "diamond").matches(quest, QuestState.LOCKED, 0));
    }

    @Test
    void searchAndChipsMustBothMatch() {
        QuestFilter filter = new QuestFilter(EnumSet.of(QuestFilter.Category.AVAILABLE), "iron");
        assertTrue(filter.matches(quest("iron", 0), QuestState.AVAILABLE, 0));
        assertFalse(filter.matches(quest("iron", 0), QuestState.CLAIMED, 1));
        assertFalse(filter.matches(quest("gold", 0), QuestState.AVAILABLE, 0));
    }

    @Test
    void listSectionsGroupByStateInCanvasOrder() {
        QuestView claimable = quest("claimable", 5);
        QuestView activeRight = quest("active_right", 4);
        QuestView activeLeft = quest("active_left", 1);
        QuestView fresh = quest("fresh", 2);
        QuestView locked = quest("locked", 3);
        QuestView done = quest("done", 0);
        QuestView failed = quest("failed", 6);
        Map<Identifier, QuestState> states = Map.of(
                claimable.id(), QuestState.COMPLETED,
                activeRight.id(), QuestState.ACTIVE,
                activeLeft.id(), QuestState.ACTIVE,
                fresh.id(), QuestState.ACTIVE,
                locked.id(), QuestState.LOCKED,
                done.id(), QuestState.CLAIMED,
                failed.id(), QuestState.FAILED);
        Map<Identifier, Float> progress = Map.of(activeRight.id(), 0.5F, activeLeft.id(), 0.1F);
        List<QuestView> all = List.of(claimable, activeRight, activeLeft, fresh, locked, done, failed);

        List<QuestListView.Section> sections = QuestListView.sections(all, states::get,
                quest -> progress.getOrDefault(quest.id(), 0.0F), QuestFilter.NONE);
        assertEquals(List.of(QuestListView.Group.CLAIMABLE, QuestListView.Group.IN_PROGRESS, QuestListView.Group.AVAILABLE,
                QuestListView.Group.LOCKED, QuestListView.Group.COMPLETED, QuestListView.Group.OTHER),
                sections.stream().map(QuestListView.Section::group).toList());
        assertEquals(List.of(activeLeft.id(), activeRight.id()), sections.get(1).quests().stream().map(QuestView::id).toList());

        List<QuestListView.Section> filtered = QuestListView.sections(all, states::get,
                quest -> progress.getOrDefault(quest.id(), 0.0F), new QuestFilter(EnumSet.of(QuestFilter.Category.IN_PROGRESS), "right"));
        assertEquals(1, filtered.size());
        assertEquals(List.of(activeRight.id()), filtered.getFirst().quests().stream().map(QuestView::id).toList());
    }
}
