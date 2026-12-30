package com.daqem.questlines.client.gui.book;

import com.daqem.questlines.book.QuestShape;
import com.daqem.questlines.book.objective.ObjectiveKind;
import com.daqem.questlines.client.data.ClientQuestData;
import com.daqem.questlines.network.view.ObjectiveView;
import com.daqem.questlines.network.view.QuestProgressView;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.network.view.RewardView;
import com.daqem.questlines.progress.QuestState;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.daqem.questlines.client.gui.book.BookFixtures.id;
import static org.junit.jupiter.api.Assertions.assertEquals;

class BookNarrationTest {

    private static final Identifier LINE = id("line");

    @AfterEach
    void clear() {
        ClientQuestData.clear();
    }

    private static ObjectiveView objective(String id, int count, boolean optional) {
        return new ObjectiveView(id, Component.literal(id), Optional.empty(), count, ObjectiveKind.EVENT, optional);
    }

    private static QuestView quest(String path, List<ObjectiveView> objectives, List<RewardView> rewards, boolean optional, boolean autoClaim) {
        return BookFixtures.quest(path, LINE, 0, 0, QuestShape.SQUARE, List.of(), objectives, rewards, optional, autoClaim);
    }

    private static void load(QuestView quest, QuestState state, Map<String, Integer> counts) {
        BookFixtures.setBook(List.of(BookFixtures.line("line", 0)), List.of(quest),
                List.of(new QuestProgressView(quest.id(), state, counts, false)));
    }

    /** The narrated parts between the separators: the translation key and arguments, or the plain text. */
    private static List<String> parts(Component narration) {
        List<Component> siblings = narration.getSiblings();
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < siblings.size(); i++) {
            Component part = siblings.get(i);
            if (i % 2 == 1) {
                assertEquals(CommonComponents.NARRATION_SEPARATOR, part);
                continue;
            }
            if (part.getContents() instanceof TranslatableContents translatable) {
                List<String> args = new ArrayList<>();
                for (Object arg : translatable.getArgs()) {
                    args.add(arg instanceof Component text ? text.getString() : String.valueOf(arg));
                }
                parts.add(args.isEmpty() ? translatable.getKey() : translatable.getKey() + args);
            } else {
                parts.add(part.getString());
            }
        }
        return parts;
    }

    @Test
    void nodeReadsTitleStateAndRequiredProgress() {
        QuestView quest = quest("gather", List.of(objective("logs", 3, false), objective("bonus", 1, true), objective("planks", 4, false)),
                List.of(), false, false);
        load(quest, QuestState.ACTIVE, Map.of("logs", 3, "planks", 1));
        assertEquals(List.of("gather", "questlines.screen.state.active", "questlines.narration.progress[1, 2]"),
                parts(BookNarration.node(quest)));
    }

    @Test
    void nodeLeavesOutProgressOutsideActiveQuestsAndMarksOptionalOnes() {
        QuestView quest = quest("side", List.of(objective("logs", 3, false)), List.of(), true, false);
        load(quest, QuestState.AVAILABLE, Map.of());
        assertEquals(List.of("side", "questlines.screen.state.available", "questlines.screen.optional"), parts(BookNarration.node(quest)));
    }

    @Test
    void completedQuestsReadAsClaimableUnlessTheyClaimThemselves() {
        QuestView manual = quest("manual", List.of(), List.of(), false, false);
        load(manual, QuestState.COMPLETED, Map.of());
        assertEquals(List.of("manual", "questlines.screen.filter.claimable"), parts(BookNarration.node(manual)));

        QuestView auto = quest("auto", List.of(), List.of(), false, true);
        load(auto, QuestState.COMPLETED, Map.of());
        assertEquals(List.of("auto", "questlines.screen.state.completed"), parts(BookNarration.node(auto)));
    }

    @Test
    void unknownQuestsReadAsLocked() {
        QuestView quest = quest("unseen", List.of(objective("logs", 3, false)), List.of(), false, false);
        BookFixtures.setBook(List.of(), List.of(), List.of());
        assertEquals(List.of("unseen", "questlines.screen.state.locked"), parts(BookNarration.node(quest)));
    }

    @Test
    void detailsListEveryObjectiveWithItsCountAndEveryReward() {
        RewardView xp = new RewardView(Component.literal("10 XP"), Optional.empty(), 10, RewardView.Kind.SIMPLE, List.of(), Optional.empty());
        QuestView quest = quest("gather", List.of(objective("logs", 3, false), objective("planks", 4, false)), List.of(xp), false, false);
        load(quest, QuestState.ACTIVE, Map.of("logs", 5, "planks", 1));
        assertEquals(List.of(
                "gather", "questlines.screen.state.active", "questlines.narration.progress[1, 2]",
                "questlines.narration.objective_done[logs, 3, 3]",
                "questlines.narration.objective[planks, 1, 4]",
                "questlines.narration.reward[10 XP]"), flatten(BookNarration.details(quest)));
    }

    /** {@code details} nests the node line as its first part. */
    private static List<String> flatten(Component details) {
        List<String> parts = new ArrayList<>(parts(details.getSiblings().getFirst()));
        List<String> rest = parts(details);
        parts.addAll(rest.subList(1, rest.size()));
        return parts;
    }
}
