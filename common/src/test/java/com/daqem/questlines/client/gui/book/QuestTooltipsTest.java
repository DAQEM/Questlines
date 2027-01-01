package com.daqem.questlines.client.gui.book;

import com.daqem.questlines.book.QuestShape;
import com.daqem.questlines.book.Requirement;
import com.daqem.questlines.book.objective.ObjectiveKind;
import com.daqem.questlines.client.data.ClientQuestData;
import com.daqem.questlines.client.gui.Theme;
import com.daqem.questlines.client.gui.theme.ThemeColor;
import com.daqem.questlines.client.gui.theme.ThemeDefinition;
import com.daqem.questlines.network.view.ObjectiveView;
import com.daqem.questlines.network.view.QuestProgressView;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.network.view.RequirementView;
import com.daqem.questlines.progress.QuestState;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.daqem.questlines.client.gui.book.BookFixtures.id;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuestTooltipsTest {

    private static final Identifier LINE = id("line");
    private ThemeDefinition previousTheme;

    @BeforeEach
    void theme() {
        // Draw with the built-in defaults instead of the configured book theme.
        previousTheme = Theme.enter(ThemeDefinition.DEFAULTS);
    }

    @AfterEach
    void clear() {
        Theme.restore(previousTheme);
        ClientQuestData.clear();
    }

    private static String key(Component line) {
        return ((TranslatableContents) line.getContents()).getKey();
    }

    /** The server decides {@code met}; the tooltip only lists the requirements it marked unmet. */
    private static RequirementView requires(String quest, boolean met) {
        return new RequirementView(Requirement.Kind.QUEST, id(quest), "", Requirement.State.COMPLETED, Component.literal(quest), met);
    }

    private static QuestView quest(String path, List<RequirementView> requires, List<ObjectiveView> objectives, boolean optional) {
        return BookFixtures.quest(path, LINE, 0, 0, QuestShape.SQUARE, requires, objectives, List.of(), optional, false);
    }

    private static void load(List<QuestView> quests, Map<QuestView, QuestState> states) {
        BookFixtures.setBook(List.of(BookFixtures.line("line", 0)), quests, states.entrySet().stream()
                .map(entry -> new QuestProgressView(entry.getKey().id(), entry.getValue(), Map.of("logs", 1), false)).toList());
    }

    @Test
    void lockedQuestListsTheRequirementsStillMissing() {
        QuestView done = quest("done", List.of(), List.of(), false);
        QuestView open = quest("open", List.of(), List.of(), false);
        QuestView other = quest("other", List.of(), List.of(), false);
        QuestView locked = quest("locked", List.of(requires("done", true), requires("open", false), requires("other", false)), List.of(), false);
        load(List.of(done, open, other, locked), Map.of(done, QuestState.CLAIMED, open, QuestState.ACTIVE));

        List<Component> lines = QuestTooltips.quest(locked);
        assertEquals(3, lines.size());
        assertEquals("locked", lines.get(0).getString());
        assertEquals("questlines.screen.state.locked", key(lines.get(1)));
        assertEquals(TextColor.fromRgb(ThemeDefinition.DEFAULTS.color(ThemeColor.ring(QuestState.LOCKED)) & 0xFFFFFF),
                lines.get(1).getStyle().getColor(), "the state is shown in the theme's ring color");
        Component missing = lines.get(2);
        assertEquals("questlines.screen.requires", key(missing));
        assertEquals("questlines.screen.requires: open, other", missing.getString());
        assertEquals(TextColor.fromLegacyFormat(ChatFormatting.DARK_GRAY), missing.getStyle().getColor());
    }

    @Test
    void lockedQuestWithEveryRequirementMetShowsNoRequirementLine() {
        QuestView done = quest("done", List.of(), List.of(), false);
        QuestView locked = quest("locked", List.of(requires("done", true)), List.of(), false);
        load(List.of(done, locked), Map.of(done, QuestState.COMPLETED));
        assertEquals(2, QuestTooltips.quest(locked).size());
    }

    @Test
    void activeQuestCountsTheRequiredObjectivesDone() {
        QuestView active = quest("active", List.of(), List.of(
                new ObjectiveView("logs", Component.literal("Logs"), Optional.empty(), 1, ObjectiveKind.EVENT, false),
                new ObjectiveView("stone", Component.literal("Stone"), Optional.empty(), 8, ObjectiveKind.EVENT, false),
                new ObjectiveView("bonus", Component.literal("Bonus"), Optional.empty(), 1, ObjectiveKind.EVENT, true)), true);
        load(List.of(active), Map.of(active, QuestState.ACTIVE));

        List<Component> lines = QuestTooltips.quest(active);
        assertEquals(4, lines.size());
        assertEquals("questlines.screen.state.active", key(lines.get(1)));
        TranslatableContents progress = (TranslatableContents) lines.get(2).getContents();
        assertEquals("questlines.screen.objectives_done", progress.getKey());
        assertEquals(List.of(1, 2), List.of(progress.getArgs()));
        assertEquals("questlines.screen.optional", key(lines.get(3)));
    }

    @Test
    void otherStatesShowOnlyTitleAndState() {
        QuestView claimed = quest("claimed", List.of(requires("missing", false)), List.of(
                new ObjectiveView("logs", Component.literal("Logs"), Optional.empty(), 1, ObjectiveKind.EVENT, false)), false);
        load(List.of(claimed), Map.of(claimed, QuestState.CLAIMED));
        List<Component> lines = QuestTooltips.quest(claimed);
        assertEquals(2, lines.size());
        assertEquals("questlines.screen.state.claimed", key(lines.get(1)));
    }

    @Test
    void itemHintsExplainCyclingIcons() {
        assertTrue(QuestTooltips.itemHints(1, false).isEmpty());
        List<Component> hints = QuestTooltips.itemHints(3, false);
        assertEquals(1, hints.size());
        TranslatableContents hint = (TranslatableContents) hints.getFirst().getContents();
        assertEquals("questlines.screen.cycle_hint", hint.getKey());
        assertEquals(List.of(3), List.of(hint.getArgs()));
    }
}
