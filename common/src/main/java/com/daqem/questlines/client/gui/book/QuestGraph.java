package com.daqem.questlines.client.gui.book;

import com.daqem.questlines.book.Requirement;
import com.daqem.questlines.client.gui.Theme;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.network.view.RequirementView;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The quests shown on the canvas, indexed by id, with the bounds of their positions in canvas pixels (grid units times
 * {@link QuestCanvas#GRID}). All bounds are 0 when there are no quests.
 */
record QuestGraph(List<QuestView> quests, Map<Identifier, QuestView> byId, float minX, float minY, float maxX, float maxY) {

    static final QuestGraph EMPTY = of(List.of());

    static QuestGraph of(List<QuestView> quests) {
        Map<Identifier, QuestView> byId = new HashMap<>();
        float minX = Float.MAX_VALUE;
        float minY = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE;
        float maxY = -Float.MAX_VALUE;
        for (QuestView quest : quests) {
            byId.put(quest.id(), quest);
            minX = Math.min(minX, quest.x() * QuestCanvas.GRID);
            minY = Math.min(minY, quest.y() * QuestCanvas.GRID);
            maxX = Math.max(maxX, quest.x() * QuestCanvas.GRID);
            maxY = Math.max(maxY, quest.y() * QuestCanvas.GRID);
        }
        if (quests.isEmpty()) {
            minX = minY = maxX = maxY = 0;
        }
        return new QuestGraph(quests, byId, minX, minY, maxX, maxY);
    }

    @Nullable QuestView quest(Identifier id) {
        return byId.get(id);
    }

    /** The last-drawn (topmost) quest whose node covers the canvas point, or null. */
    @Nullable QuestView questAt(double cx, double cy) {
        QuestView found = null;
        for (QuestView quest : quests) {
            double half = QuestCanvas.nodeSize(quest) / 2.0 / Theme.shapeScale(quest.shape()) + 1;
            if (Math.abs(cx - quest.x() * QuestCanvas.GRID) <= half && Math.abs(cy - quest.y() * QuestCanvas.GRID) <= half) {
                found = quest;
            }
        }
        return found;
    }

    /** The quests as points for keyboard navigation, at their map positions. */
    List<GraphNavigation.Node> navigationNodes() {
        List<GraphNavigation.Node> nodes = new ArrayList<>();
        for (QuestView quest : quests) {
            nodes.add(new GraphNavigation.Node(quest.id(), quest.x() * QuestCanvas.GRID, quest.y() * QuestCanvas.GRID));
        }
        return nodes;
    }

    /** Quests joined by a dependency line, in both directions. */
    Map<Identifier, Set<Identifier>> links() {
        Map<Identifier, Set<Identifier>> links = new HashMap<>();
        for (QuestView quest : quests) {
            for (RequirementView req : quest.requires()) {
                if (req.kind() == Requirement.Kind.QUESTLINE || !byId.containsKey(req.target())) {
                    continue;
                }
                links.computeIfAbsent(quest.id(), id -> new HashSet<>()).add(req.target());
                links.computeIfAbsent(req.target(), id -> new HashSet<>()).add(quest.id());
            }
        }
        return links;
    }
}
