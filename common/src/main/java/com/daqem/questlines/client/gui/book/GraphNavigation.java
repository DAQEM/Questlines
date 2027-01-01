package com.daqem.questlines.client.gui.book;

import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Keyboard navigation of the quest map. An arrow key first follows a dependency line that leaves the focused quest in
 * roughly that direction; when there is none it jumps to the nearest quest in that direction.
 */
final class GraphNavigation {

    enum Direction {
        UP(0, -1),
        DOWN(0, 1),
        LEFT(-1, 0),
        RIGHT(1, 0);

        final int dx;
        final int dy;

        Direction(int dx, int dy) {
            this.dx = dx;
            this.dy = dy;
        }
    }

    /** A quest on the map, at its canvas position. */
    record Node(Identifier id, double x, double y) {
    }

    /** Lines within 60 degrees of the arrow count as "that way". */
    private static final double EDGE_CONE = Math.tan(Math.toRadians(60));
    /** Without a line, quests within 45 degrees are preferred over anything else in that half of the map. */
    private static final double NEAR_CONE = 1.0;

    private GraphNavigation() {
    }

    /**
     * The quest to move to from {@code current}, or null when there is nothing in that direction.
     *
     * @param neighbours quests linked to each quest by a dependency line, in either direction
     */
    static @Nullable Identifier step(Collection<Node> nodes, Map<Identifier, Set<Identifier>> neighbours, Identifier current, Direction direction) {
        Node from = null;
        for (Node node : nodes) {
            if (node.id().equals(current)) {
                from = node;
            }
        }
        if (from == null) {
            return null;
        }
        Set<Identifier> linked = neighbours.getOrDefault(current, Set.of());
        Node best = null;
        double bestScore = Double.MAX_VALUE;
        // Pass 0: linked quests within the edge cone. Pass 1: any quest in the narrow cone. Pass 2: any quest ahead.
        for (int pass = 0; pass < 3 && best == null; pass++) {
            for (Node node : nodes) {
                if (node == from || pass == 0 && !linked.contains(node.id())) {
                    continue;
                }
                double ahead = (node.x() - from.x()) * direction.dx + (node.y() - from.y()) * direction.dy;
                double aside = Math.abs((node.x() - from.x()) * direction.dy + (node.y() - from.y()) * direction.dx);
                if (ahead <= 0.001) {
                    continue;
                }
                double cone = pass == 0 ? EDGE_CONE : pass == 1 ? NEAR_CONE : Double.MAX_VALUE;
                if (aside > ahead * cone) {
                    continue;
                }
                // Straight ahead beats a closer quest far off to the side.
                double score = ahead + aside * 2;
                if (score < bestScore || score == bestScore && node.id().toString().compareTo(best.id().toString()) < 0) {
                    bestScore = score;
                    best = node;
                }
            }
        }
        return best == null ? null : best.id();
    }

    /** The quest closest to a point, for example the middle of the view, or null when there are none. */
    static @Nullable Identifier nearest(Collection<Node> nodes, double x, double y) {
        Node best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Node node : nodes) {
            double distance = (node.x() - x) * (node.x() - x) + (node.y() - y) * (node.y() - y);
            if (distance < bestDistance || distance == bestDistance && best != null && node.id().toString().compareTo(best.id().toString()) < 0) {
                bestDistance = distance;
                best = node;
            }
        }
        return best == null ? null : best.id();
    }

    /** The next or previous entry of a list, wrapping around; the first (or last) entry when {@code current} is not in it. */
    static @Nullable Identifier cycle(List<Identifier> order, @Nullable Identifier current, boolean forward) {
        if (order.isEmpty()) {
            return null;
        }
        int index = current == null ? -1 : order.indexOf(current);
        if (index < 0) {
            return forward ? order.getFirst() : order.getLast();
        }
        return order.get(Math.floorMod(index + (forward ? 1 : -1), order.size()));
    }
}
