package com.daqem.questlines.client.gui.book;

import com.daqem.questlines.book.Appearance;
import com.daqem.questlines.book.QuestShape;
import com.daqem.questlines.client.data.ClientQuestData;
import com.daqem.questlines.network.view.BookView;
import com.daqem.questlines.network.view.ObjectiveView;
import com.daqem.questlines.network.view.QuestProgressView;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.network.view.QuestlineView;
import com.daqem.questlines.network.view.RequirementView;
import com.daqem.questlines.network.view.RewardView;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.List;
import java.util.Optional;

/** Small builders for the client book views the quest book tests feed in. */
public final class BookFixtures {

    private BookFixtures() {
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("test", path);
    }

    static QuestlineView line(String path, int order) {
        return new QuestlineView(id(path), Component.literal(path), List.of(), Optional.empty(), order, Optional.empty(), Optional.empty());
    }

    static QuestView quest(String path, Identifier line, float x, float y) {
        return quest(path, line, x, y, QuestShape.SQUARE, List.of(), List.of(), List.of(), false, false);
    }

    static QuestView quest(String path, Identifier line, float x, float y, QuestShape shape, List<RequirementView> requires,
                           List<ObjectiveView> objectives, List<RewardView> rewards, boolean optional, boolean autoClaim) {
        return QuestView.builder(id(path), line, Component.literal(path)).position(x, y).shape(shape).requires(requires)
                .optional(optional).autoClaim(autoClaim).objectives(objectives).rewards(rewards).build();
    }

    /** Loads a book into the client data, as the server's book packet would. */
    static void setBook(List<QuestlineView> lines, List<QuestView> quests, List<QuestProgressView> progress) {
        ClientQuestData.setBook(new BookView(Optional.empty(), List.of(), lines, quests, progress, List.of(),
                Appearance.NONE));
    }
}
