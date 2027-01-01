package com.daqem.questlines.client.gui.book;

import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Back and forward through the quests opened in the book, like a browser history. Opening a quest after going back
 * drops the quests ahead of it; the oldest entries go once there are more than 32.
 */
final class BookHistory {

    private static final int LIMIT = 32;

    private final List<Identifier> entries = new ArrayList<>();
    private int index = -1;

    /** Adds the quest after the current entry, unless it already is the current entry. */
    void record(Identifier questId) {
        if (index >= 0 && index < entries.size() && entries.get(index).equals(questId)) {
            return;
        }
        while (entries.size() > index + 1) {
            entries.removeLast();
        }
        entries.add(questId);
        if (entries.size() > LIMIT) {
            entries.removeFirst();
        }
        index = entries.size() - 1;
    }

    boolean canGoBack() {
        return index > 0;
    }

    boolean canGoForward() {
        return index >= 0 && index < entries.size() - 1;
    }

    /** Steps back and returns the quest to show, or null at the oldest entry. */
    @Nullable Identifier back() {
        if (!canGoBack()) {
            return null;
        }
        index--;
        return entries.get(index);
    }

    /** Steps forward and returns the quest to show, or null at the newest entry. */
    @Nullable Identifier forward() {
        if (!canGoForward()) {
            return null;
        }
        index++;
        return entries.get(index);
    }
}
