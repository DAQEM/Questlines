package com.daqem.questlines.client.gui.book;

import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;

/**
 * Quest book view state kept for the rest of the game session, so reopening the book returns to the same place.
 */
public final class BookSession {

    static @Nullable Identifier questline;
    static double sidebarScroll;
    /** State chips switched on above the canvas. */
    static final EnumSet<QuestFilter.Category> FILTERS = EnumSet.noneOf(QuestFilter.Category.class);
    /** Whether the questline is shown as a list instead of the graph. */
    static boolean listView;
    /** Whether the "What's next" page is shown instead of a questline. */
    static boolean home;
    private static final Map<Identifier, Camera> CAMERAS = new HashMap<>();
    private static final Map<Identifier, Boolean> COLLAPSED_CATEGORIES = new HashMap<>();

    private BookSession() {
    }

    static void reset() {
        questline = null;
        sidebarScroll = 0;
        FILTERS.clear();
        listView = false;
        home = false;
        CAMERAS.clear();
        COLLAPSED_CATEGORIES.clear();
    }

    /** The questline the book showed last, or null. */
    public static @Nullable Identifier lastQuestline() {
        return questline;
    }

    static boolean isCategoryCollapsed(Identifier categoryId, boolean defaultCollapsed) {
        return COLLAPSED_CATEGORIES.getOrDefault(categoryId, defaultCollapsed);
    }

    static void toggleCategory(Identifier categoryId, boolean defaultCollapsed) {
        COLLAPSED_CATEGORIES.put(categoryId, !isCategoryCollapsed(categoryId, defaultCollapsed));
    }

    public static @Nullable Camera camera(Identifier questline) {
        return CAMERAS.get(questline);
    }

    static void saveCamera(Identifier questline, double x, double y, float zoom) {
        CAMERAS.put(questline, new Camera(x, y, zoom));
    }

    /** Canvas position at the center of the view, and the zoom level. */
    public record Camera(double x, double y, float zoom) {
    }
}
