package com.daqem.questlines.client.gui.editor;

import net.minecraft.util.Util;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What the inspector shows: the tab, the search text, the open list entry, the stack of nested editors and a field
 * outlined for a few seconds. It outlives inspector rebuilds and editor screens, so the view stays put while editing.
 */
final class InspectorView {

    private static final Pattern LIST_FIELD = Pattern.compile("^(objectives|rewards)\\[(\\d+)](?:\\.([A-Za-z0-9_]+))?");
    private static final long HIGHLIGHT_MILLIS = 4000;

    String tab = "quest";
    String filter = "";
    /** The open entry of the objectives or rewards list, or -1. */
    int entry = -1;
    /** The nested editors opened from the quest form, outermost first. */
    final List<NestedInspector.Frame> frames = new ArrayList<>();
    /** The open entry of the innermost nested list, or -1. */
    int frameEntry = -1;
    /** Whether the innermost nested editor shows raw JSON. */
    boolean frameJson;
    private @Nullable String highlight;
    private long highlightTime;
    private boolean scrollToHighlight;

    /** Back to the quest form's top level. */
    void closeNested() {
        entry = -1;
        frames.clear();
        frameEntry = -1;
    }

    /**
     * Shows the field a problem points at, such as {@code objectives[1].item} or {@code fail_on[0].action}: the right
     * tab and list entry, scrolled to the field, which is outlined for a few seconds.
     */
    void focus(@Nullable String field) {
        frames.clear();
        frameEntry = -1;
        frameJson = false;
        filter = "";
        highlight = null;
        if (field == null || field.isEmpty()) {
            tab = "quest";
            return;
        }
        Matcher list = LIST_FIELD.matcher(field);
        if (list.find()) {
            tab = list.group(1);
            entry = Integer.parseInt(list.group(2));
            highlight = list.group(3);
        } else {
            tab = "quest";
            highlight = field.split("[.\\[]", 2)[0];
        }
        highlightTime = Util.getMillis();
        scrollToHighlight = true;
    }

    /** The field to scroll to once, after {@link #focus}, or null. */
    @Nullable String takeScrollTarget() {
        if (!scrollToHighlight || highlight == null) {
            return null;
        }
        scrollToHighlight = false;
        return highlight;
    }

    /** Whether the row of a field is outlined now. */
    boolean highlighted(@Nullable String key) {
        return key != null && key.equals(highlight) && Util.getMillis() - highlightTime < HIGHLIGHT_MILLIS;
    }
}
