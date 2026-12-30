package com.daqem.questlines.client.gui.book;

import com.daqem.questlines.client.gui.GuiUtil;
import com.daqem.questlines.client.gui.Theme;
import com.daqem.questlines.client.gui.theme.ThemeColor;
import com.daqem.questlines.client.gui.theme.ThemeSprite;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.progress.QuestState;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * The "quest log": the questline as a list grouped by state, for players who prefer it to the graph. Uses the same
 * filters and search as the canvas, but leaves out quests that do not match instead of dimming them.
 */
final class QuestListView {

    /** Sections of the list, in the order they are shown. */
    enum Group {
        CLAIMABLE("questlines.screen.filter.claimable", ThemeSprite.BADGE_CLAIM),
        IN_PROGRESS("questlines.screen.filter.in_progress", ThemeSprite.BADGE_ACTIVE),
        AVAILABLE("questlines.screen.filter.available", ThemeSprite.BADGE_ALERT),
        LOCKED("questlines.screen.state.locked", ThemeSprite.BADGE_LOCK),
        COMPLETED("questlines.screen.filter.completed", ThemeSprite.BADGE_CHECK),
        OTHER("questlines.screen.list.other", ThemeSprite.BADGE_EXCLUDED);

        final String key;
        /** State badge that marks the section. */
        final ThemeSprite badge;

        Group(String key, ThemeSprite badge) {
            this.key = key;
            this.badge = badge;
        }

        static Group of(QuestView quest, QuestState state, float progress) {
            QuestFilter.Category category = QuestFilter.Category.of(quest, state, progress);
            if (category == null) {
                return state == QuestState.LOCKED ? LOCKED : OTHER;
            }
            return switch (category) {
                case AVAILABLE -> AVAILABLE;
                case IN_PROGRESS -> IN_PROGRESS;
                case CLAIMABLE -> CLAIMABLE;
                case COMPLETED -> COMPLETED;
            };
        }
    }

    record Section(Group group, List<QuestView> quests) {
    }

    /** Groups the quests that pass the filter, each section in canvas order; empty sections are left out. */
    static List<Section> sections(List<QuestView> quests, Function<Identifier, QuestState> stateOf,
                                  Function<QuestView, Float> progressOf, QuestFilter filter) {
        Map<Group, List<QuestView>> grouped = new EnumMap<>(Group.class);
        for (QuestView quest : quests) {
            QuestState state = stateOf.apply(quest.id());
            float progress = progressOf.apply(quest);
            if (!filter.matches(quest, state, progress)) {
                continue;
            }
            grouped.computeIfAbsent(Group.of(quest, state, progress), group -> new ArrayList<>()).add(quest);
        }
        List<Section> sections = new ArrayList<>();
        for (Group group : Group.values()) {
            List<QuestView> members = grouped.get(group);
            if (members != null) {
                members.sort(BookNavigation.CANVAS_ORDER);
                sections.add(new Section(group, List.copyOf(members)));
            }
        }
        return sections;
    }

    private static final int HEADER = 14;
    private static final int PAD = 6;

    private final BookUi ui;
    private final ColumnScroll scroll = new ColumnScroll();
    /** Quests whose rows were drawn this frame, to mark them as seen. */
    final List<Identifier> onScreen = new ArrayList<>();
    /** Quest under the cursor this frame, for the screen's tooltip. */
    @Nullable QuestView hovered;
    /** Quest the keyboard focus is on, outlined; null when none. */
    @Nullable Identifier keyboardFocus;
    /** Quest to scroll into view on the next frame, after a keyboard move. */
    @Nullable Identifier reveal;

    QuestListView(BookUi ui) {
        this.ui = ui;
    }

    void resetScroll() {
        scroll.reset();
    }

    void scroll(double amount, int viewHeight) {
        scroll.scroll(amount, viewHeight);
    }

    void render(GuiGraphicsExtractor graphics, int x0, int y0, int x1, int y1, List<Section> sections,
                @Nullable Identifier selected, Function<Identifier, QuestState> stateOf, Function<QuestView, Float> progressOf,
                Predicate<Identifier> isNew, Consumer<QuestView> open) {
        hovered = null;
        onScreen.clear();
        int top = y0;
        // Leave the bottom toolbar row free.
        int bottom = y1 - 22;
        int view = bottom - top;
        scroll.begin(graphics, ui, x0, top, x1, bottom);
        int left = x0 + PAD;
        int right = x1 - PAD - (scroll.overflows(view) ? 4 : 0);
        int row = rowHeight();
        int y = top + 3 - scroll.offset();
        int revealTop = Integer.MIN_VALUE;
        if (sections.isEmpty()) {
            graphics.centeredText(ui.font, Component.translatable("questlines.screen.no_matches"), (x0 + x1) / 2, top + 20, Theme.color(ThemeColor.TEXT_MUTED));
        }
        for (Section section : sections) {
            Component title = Component.translatable(section.group().key).withStyle(ChatFormatting.BOLD)
                    .append(Component.literal("  " + section.quests().size()).withStyle(ChatFormatting.RESET));
            BookUi.badge(graphics, section.group().badge, left, y + 1, 9);
            graphics.text(ui.font, title, left + 11, y + 2, Theme.color(ThemeColor.TEXT_DARK), false);
            int titleWidth = ui.font.width(title) + 15;
            graphics.fill(left + titleWidth, y + 6, right, y + 7, Theme.color(ThemeColor.PAPER_LINE));
            y += HEADER;
            for (QuestView quest : section.quests()) {
                if (quest.id().equals(reveal)) {
                    revealTop = y + scroll.offset() - top;
                }
                if (y + row >= top && y <= bottom) {
                    onScreen.add(quest.id());
                    renderRow(graphics, quest, left, y, right, row, quest.id().equals(selected), stateOf.apply(quest.id()),
                            progressOf.apply(quest), isNew.test(quest.id()), open);
                }
                y += row + 2;
            }
            y += 4;
        }
        int contentHeight = y + scroll.offset() - top;
        if (revealTop != Integer.MIN_VALUE) {
            scroll.reveal(revealTop - HEADER, revealTop + row, view, 3);
            reveal = null;
        }
        scroll.end(graphics, ui, x1, top, bottom, contentHeight);
    }

    /** Row height: two lines of quest text, at least the 22 px the node icon needs. */
    private int rowHeight() {
        return Math.max(22, secondLine() + Math.round(9 * ui.textScale()) + 1);
    }

    private int secondLine() {
        return 3 + Math.round(9 * ui.textScale());
    }

    private void renderRow(GuiGraphicsExtractor graphics, QuestView quest, int x0, int y, int x1, int row, boolean selected,
                           QuestState state, float progress, boolean isNew, Consumer<QuestView> open) {
        boolean hover = ui.clickable(graphics, x0, y, x1, y + row, BookNarration.node(quest), () -> open.accept(quest));
        if (ui.hovered(x0, y, x1, y + row)) {
            hovered = quest;
        }
        if (selected) {
            graphics.fill(x0, y, x1, y + row, Theme.color(ThemeColor.GOLD));
            graphics.fill(x0 + 1, y + 1, x1 - 1, y + row - 1, Theme.color(ThemeColor.HIGHLIGHT_BACKGROUND));
        } else if (hover) {
            graphics.fill(x0, y, x1, y + row, Theme.color(ThemeColor.ROW_HOVER));
        }
        if (quest.id().equals(keyboardFocus)) {
            ui.focusOutline(graphics, x0 + 1, y + 1, x1 - 1, y + row - 1);
        }
        int node = 18;
        int nx = x0 + 2;
        int ny = y + 2;
        BookUi.questNode(graphics, quest, state, nx, ny, node, 0.75F);

        int textX = nx + node + 5;
        int textWidth = x1 - textX - 4 - (isNew ? 8 : 0);
        int second = y + secondLine();
        ui.text(graphics, ui.ellipsize(quest.title(), textWidth), textX, y + 3, Theme.color(ThemeColor.TEXT_DARK));
        if (isNew) {
            QuestBookScreen.newDot(graphics, x1 - 8, y + 4);
        }
        if (state == QuestState.ACTIVE && progress > 0) {
            String pct = Math.round(progress * 100) + "%";
            int barWidth = Math.max(10, Math.min(80, textWidth - ui.width(pct) - 4));
            GuiUtil.progressBar(graphics, textX, second + 3, barWidth, 3, progress, Theme.color(ThemeColor.BAR_BACKGROUND), Theme.color(ThemeColor.BAR_FILL));
            ui.text(graphics, pct, textX + barWidth + 4, second, Theme.color(ThemeColor.TEXT_MUTED));
        } else {
            Component detail = quest.subtitle().getString().isEmpty()
                    ? Component.translatable(Theme.stateKey(state))
                    : quest.subtitle();
            ui.text(graphics, ui.ellipsize(detail, textWidth), textX, second, Theme.color(ThemeColor.TEXT_MUTED));
        }
    }
}
