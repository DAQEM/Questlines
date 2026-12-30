package com.daqem.questlines.client.gui.editor;

import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;

/** A value inside a quest's draft document: the quest and the JSON path (keys and list indexes) to the value. */
record QuestPath(Identifier quest, List<Object> path) {

    /** The document itself. */
    static QuestPath root(Identifier quest) {
        return new QuestPath(quest, List.of());
    }

    /** The value one key or index further in. */
    QuestPath child(Object step) {
        List<Object> result = new ArrayList<>(path);
        result.add(step);
        return new QuestPath(quest, List.copyOf(result));
    }
}
