package com.daqem.questlines.client.gui.book;

import com.daqem.questlines.book.Requirement;
import com.daqem.questlines.book.RequirementMode;
import com.daqem.questlines.client.data.ClientQuestData;
import com.daqem.questlines.client.gui.GuiUtil;
import com.daqem.questlines.client.gui.Theme;
import com.daqem.questlines.client.gui.theme.ThemeColor;
import com.daqem.questlines.client.gui.theme.ThemeSprite;
import com.daqem.questlines.client.lang.TranslatedLines;
import com.daqem.questlines.network.view.QuestProgressView;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.network.view.RequirementView;
import com.daqem.questlines.progress.QuestState;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/**
 * The top of the quest detail panel: the title block with state chips, timing, the requirements of a locked quest, and
 * the story (the description, in pages, and the notes shown once the quest is done).
 */
final class DetailOverview {

    /** Side of the quest node drawn beside the title. */
    private static final int NODE = 22;
    /** Room kept free right of the title for the history arrows and the share, pin and close buttons. */
    private static final int BUTTONS_WIDTH = 62;

    private final BookUi ui;
    private final DetailColumn column;
    private final Consumer<Identifier> openQuest;
    private final Consumer<Identifier> openQuestline;
    private final Runnable scrollToTop;
    private int descriptionPage;

    DetailOverview(BookUi ui, DetailColumn column, Consumer<Identifier> openQuest, Consumer<Identifier> openQuestline,
                   Runnable scrollToTop) {
        this.ui = ui;
        this.column = column;
        this.openQuest = openQuest;
        this.openQuestline = openQuestline;
        this.scrollToTop = scrollToTop;
    }

    /** Back to the first description page, for a newly shown quest. */
    void reset() {
        descriptionPage = 0;
    }

    /** Title block, timing and, while the quest is locked, what it requires. */
    int renderHeading(QuestDetailPanel.Frame f, int y) {
        y = renderTitle(f, y);
        y = renderChips(f, y);
        y = renderTiming(f, y);
        if (f.state() == QuestState.LOCKED && !f.quest().requires().isEmpty()) {
            y = renderRequirements(f, y);
        }
        return y;
    }

    /** Takes the place of the story and everything below it for quests whose details are hidden. */
    int renderHiddenNotice(QuestDetailPanel.Frame f, int y) {
        y = column.separator(f.graphics(), f.left(), y, f.width());
        return column.lines(f.graphics(), Component.translatable("questlines.screen.hidden_details").withStyle(ChatFormatting.ITALIC),
                f.left(), y, f.width(), Theme.color(ThemeColor.TEXT_MUTED));
    }

    /** The description, in pages, and once the quest is done its completion notes. */
    int renderStory(QuestDetailPanel.Frame f, int y) {
        QuestView quest = f.quest();
        if (!quest.description().isEmpty()) {
            y = renderDescriptionPages(f, TranslatedLines.expand(quest.description(), quest.id()), y);
        }
        if (f.state().isDone() && !quest.completionText().isEmpty()) {
            y = column.header(f.graphics(), Component.translatable("questlines.screen.completed_notes"), f.left(), y, f.width());
            y = column.paragraphs(f.graphics(), TranslatedLines.expand(quest.completionText(), quest.id()), f.left(), y, f.width(),
                    Theme.color(ThemeColor.TEXT_SUCCESS));
            y += 2;
        }
        return y;
    }

    /** The quest icon in a small node with its state badge, and the title and subtitle beside it. */
    private int renderTitle(QuestDetailPanel.Frame f, int y) {
        GuiGraphicsExtractor graphics = f.graphics();
        QuestView quest = f.quest();
        QuestState state = f.state();
        int left = f.left();
        BookUi.questNode(graphics, quest, state, left, y, NODE, 0.875F);

        int textLeft = left + NODE + 5;
        int textWidth = f.width() - NODE - 5 - BUTTONS_WIDTH;
        int ty = column.lines(graphics, quest.title().copy().withStyle(ChatFormatting.BOLD), textLeft, y + 1, textWidth,
                Theme.color(ThemeColor.TEXT_DARK));
        if (!quest.subtitle().getString().isEmpty()) {
            ty = column.lines(graphics, quest.subtitle(), textLeft, ty, textWidth, Theme.color(ThemeColor.TEXT_MUTED));
        }
        return Math.max(y + NODE, ty) + 3;
    }

    /** The state chip, and an "optional" chip for optional quests. */
    private int renderChips(QuestDetailPanel.Frame f, int y) {
        int chipX = f.left();
        chipX += GuiUtil.pill(f.graphics(), ui.font, Component.translatable(Theme.stateKey(f.state())).getString(), chipX, y,
                Theme.stateColor(f.state()), Theme.color(ThemeColor.STATUS_PILL_TEXT)) + 3;
        if (f.quest().optional()) {
            GuiUtil.pill(f.graphics(), ui.font, Component.translatable("questlines.screen.optional").getString(), chipX, y,
                    Theme.color(ThemeColor.PAPER_EDGE), Theme.color(ThemeColor.TAG_TEXT));
        }
        return y + 14;
    }

    /** Time left on a timed quest, when a repeating quest starts over, and how often it was completed. */
    private int renderTiming(QuestDetailPanel.Frame f, int y) {
        List<Component> lines = timingLines(f.quest());
        for (Component line : lines) {
            y = column.lines(f.graphics(), line, f.left(), y, f.width(), Theme.color(ThemeColor.TEXT_MUTED));
        }
        return lines.isEmpty() ? y : y + 3;
    }

    private static List<Component> timingLines(QuestView quest) {
        QuestProgressView progress = ClientQuestData.progress(quest.id());
        List<Component> lines = new ArrayList<>();
        if (quest.scope().isShared()) {
            lines.add(Component.translatable("questlines.screen.scope." + quest.scope().name().toLowerCase(Locale.ROOT)));
        }
        if (progress == null) {
            progress = new QuestProgressView(quest.id(), QuestState.LOCKED, Map.of(), false);
        }
        long now = System.currentTimeMillis();
        if (progress.deadline() > 0) {
            lines.add(Component.translatable("questlines.screen.time_left", duration(progress.deadline() - now)));
        }
        if (progress.resetAt() > 0) {
            String key = progress.state() == QuestState.LOCKED ? "questlines.screen.opens_in" : "questlines.screen.resets_in";
            lines.add(Component.translatable(key, duration(progress.resetAt() - now)));
        }
        if (progress.completions() > 1 || progress.completions() == 1 && progress.resetAt() > 0) {
            lines.add(Component.translatable("questlines.screen.completions", progress.completions()));
        }
        return lines;
    }

    /** Compact remaining time: 1d 4h, 3h 12m, 5m 9s or 42s. */
    static String duration(long millis) {
        long seconds = Math.max(0, (millis + 999) / 1000);
        long days = seconds / 86400;
        long hours = seconds / 3600 % 24;
        long minutes = seconds / 60 % 60;
        long secs = seconds % 60;
        if (days > 0) {
            return days + "d " + hours + "h";
        }
        if (hours > 0) {
            return hours + "h " + minutes + "m";
        }
        return minutes > 0 ? minutes + "m " + secs + "s" : secs + "s";
    }

    /** The quests and questlines a locked quest waits for, each a link that opens it. */
    private int renderRequirements(QuestDetailPanel.Frame f, int y) {
        y = column.header(f.graphics(), requirementsHeading(f.quest()), f.left(), y, f.width());
        for (RequirementView req : f.quest().requires()) {
            renderRequirement(f, req, y);
            y += 11;
        }
        return y + 2;
    }

    private static Component requirementsHeading(QuestView quest) {
        RequirementMode mode = quest.requirementMode();
        if (mode.kind() == RequirementMode.Kind.AT_LEAST && quest.requires().size() > 1) {
            return Component.translatable("questlines.screen.requires_at_least", mode.count());
        }
        if (mode.kind() == RequirementMode.Kind.ANY && quest.requires().size() > 1) {
            return Component.translatable("questlines.screen.requires_any");
        }
        return Component.translatable("questlines.screen.requires");
    }

    private void renderRequirement(QuestDetailPanel.Frame f, RequirementView req, int y) {
        int left = f.left();
        int width = f.width();
        boolean met = req.met();
        Runnable action = req.kind() == Requirement.Kind.QUESTLINE
                ? () -> openQuestline.accept(req.target())
                : () -> openQuest.accept(req.target());
        boolean hovered = ui.clickable(f.graphics(), left, y - 1, left + width, y + 10,
                Component.translatable(met ? "questlines.narration.requirement_met" : "questlines.narration.requirement", req.label()), action);
        ThemeSprite badge = met ? ThemeSprite.BADGE_CHECK
                : req.kind() == Requirement.Kind.QUESTLINE ? ThemeSprite.BADGE_LOCK
                : Theme.badge(ClientQuestData.state(req.target()), false);
        BookUi.badge(f.graphics(), badge, left, y, 8);
        Component label = req.label().copy();
        if (req.state() == Requirement.State.STARTED) {
            label = Component.empty().append(label).append(Component.literal(" "))
                    .append(Component.translatable("questlines.screen.requires_started"));
        }
        label = label.copy().withStyle(hovered ? ChatFormatting.UNDERLINE : ChatFormatting.RESET);
        f.graphics().text(ui.font, GuiUtil.ellipsize(ui.font, label, width - 10), left + 9, y,
                met ? Theme.color(ThemeColor.TEXT_MUTED) : Theme.color(ThemeColor.TEXT_DARK), false);
    }

    private int renderDescriptionPages(QuestDetailPanel.Frame f, List<Component> lines, int y) {
        List<List<Component>> pages = splitPages(lines);
        descriptionPage = Math.clamp(descriptionPage, 0, Math.max(0, pages.size() - 1));
        y = column.separator(f.graphics(), f.left(), y, f.width());
        y = column.paragraphs(f.graphics(), pages.get(descriptionPage), f.left(), y, f.width(), Theme.color(ThemeColor.TEXT_DARK));
        if (pages.size() > 1) {
            y = renderPageButtons(f, pages.size(), y + 2);
        }
        return y + 2;
    }

    /** Previous and next page buttons with "page/total" between them. */
    private int renderPageButtons(QuestDetailPanel.Frame f, int total, int y) {
        int left = f.left();
        int width = f.width();
        boolean hasPrev = descriptionPage > 0;
        boolean hasNext = descriptionPage < total - 1;
        ui.button(f.graphics(), left, y, 22, 12, Component.literal("<"), BookUi.Style.SLATE, hasPrev, () -> {
            descriptionPage = Math.max(0, descriptionPage - 1);
            scrollToTop.run();
        });
        ui.button(f.graphics(), left + width - 22, y, 22, 12, Component.literal(">"), BookUi.Style.SLATE, hasNext, () -> {
            descriptionPage = Math.min(total - 1, descriptionPage + 1);
            scrollToTop.run();
        });
        String label = (descriptionPage + 1) + "/" + total;
        f.graphics().centeredText(ui.font, label, left + width / 2, y + 2, Theme.color(ThemeColor.TEXT_MUTED));
        return y + 14;
    }

    /** Splits description lines into pages at lines that are just "---". There is always at least one page. */
    static List<List<Component>> splitPages(List<Component> lines) {
        List<List<Component>> pages = new ArrayList<>();
        List<Component> current = new ArrayList<>();
        for (Component line : lines) {
            if (line.getString().trim().equals("---")) {
                if (!current.isEmpty()) {
                    pages.add(current);
                    current = new ArrayList<>();
                }
            } else {
                current.add(line);
            }
        }
        if (!current.isEmpty() || pages.isEmpty()) {
            pages.add(current);
        }
        return pages;
    }
}
