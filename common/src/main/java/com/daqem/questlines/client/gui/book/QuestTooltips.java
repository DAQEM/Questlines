package com.daqem.questlines.client.gui.book;

import com.daqem.questlines.client.BookKeys;
import com.daqem.questlines.client.data.ClientQuestData;
import com.daqem.questlines.client.gui.Theme;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.network.view.RequirementView;
import com.daqem.questlines.progress.QuestState;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** Tooltip lines of the quest book: a quest's title, state and what it still needs, and hints under quest items. */
final class QuestTooltips {

    private QuestTooltips() {
    }

    /** The tooltip of a quest node, list row or home card. */
    static List<Component> quest(QuestView quest) {
        QuestState state = ClientQuestData.state(quest.id());
        List<Component> lines = new ArrayList<>();
        lines.add(quest.title());
        if (!quest.subtitle().getString().isEmpty()) {
            lines.add(quest.subtitle().copy().withStyle(ChatFormatting.GRAY));
        }
        lines.add(Component.translatable(Theme.stateKey(state)).withColor(Theme.stateColor(state) & 0xFFFFFF));
        Component detail = state == QuestState.LOCKED ? missingRequirements(quest)
                : state == QuestState.ACTIVE && !quest.detailsHidden() ? objectivesDone(quest) : null;
        if (detail != null) {
            lines.add(detail);
        }
        if (quest.optional()) {
            lines.add(Component.translatable("questlines.screen.optional").withStyle(ChatFormatting.DARK_AQUA));
        }
        return lines;
    }

    /** "Requires: a, b" for a locked quest, or null when every requirement is met. */
    private static @Nullable Component missingRequirements(QuestView quest) {
        List<Component> missing = new ArrayList<>();
        for (RequirementView req : quest.requires()) {
            if (!req.met()) {
                missing.add(req.label());
            }
        }
        if (missing.isEmpty()) {
            return null;
        }
        MutableComponent requires = Component.translatable("questlines.screen.requires").append(": ");
        for (int i = 0; i < missing.size(); i++) {
            if (i > 0) {
                requires.append(", ");
            }
            requires.append(missing.get(i));
        }
        return requires.withStyle(ChatFormatting.DARK_GRAY);
    }

    /** How many required objectives an active quest has done, or null when it has none. */
    private static @Nullable Component objectivesDone(QuestView quest) {
        ObjectiveTally tally = ObjectiveTally.of(quest);
        return tally.total() > 0
                ? Component.translatable("questlines.screen.objectives_done", tally.done(), tally.total()).withStyle(ChatFormatting.GRAY)
                : null;
    }

    /** Extra tooltip lines under quest items: how to pause a cycling icon and how to open recipes. */
    static List<Component> itemHints(int cycleSize, boolean recipeViewer) {
        List<Component> hints = new ArrayList<>();
        if (cycleSize > 1) {
            hints.add(Component.translatable("questlines.screen.cycle_hint", cycleSize).withStyle(ChatFormatting.DARK_GRAY));
        }
        if (recipeViewer) {
            hints.add(Component.translatable("questlines.screen.recipe_hint", BookKeys.RECIPES.label()).withStyle(ChatFormatting.DARK_GRAY));
        }
        return hints;
    }
}
