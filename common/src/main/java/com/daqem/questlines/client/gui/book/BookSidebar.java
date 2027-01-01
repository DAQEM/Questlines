package com.daqem.questlines.client.gui.book;

import com.daqem.questlines.client.BookKeys;
import com.daqem.questlines.client.data.ClientQuestData;
import com.daqem.questlines.client.gui.GuiUtil;
import com.daqem.questlines.client.gui.Theme;
import com.daqem.questlines.client.gui.theme.ThemeColor;
import com.daqem.questlines.client.gui.theme.ThemeMetric;
import com.daqem.questlines.client.gui.theme.ThemeSprite;
import com.daqem.questlines.client.lang.TranslatedLines;
import com.daqem.questlines.network.view.CategoryView;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.network.view.QuestlineView;
import com.daqem.questlines.progress.QuestState;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The sidebar left of the canvas: the search field, the Home entry, and the questlines grouped under their
 * collapsible categories, each with its icon, claim count, "new" dot and progress bar. While searching, the matching
 * quests of the whole book replace the questline list. Entry sizes follow the text scale.
 */
final class BookSidebar {

    private static final int ENTRY_HEIGHT = 24;
    private static final int CATEGORY_HEIGHT = 15;
    private static final int ENTRY_GAP = 2;
    private static final int HOME_HEIGHT = 20;
    private static final ItemStack HOME_ICON = new ItemStack(Items.COMPASS);

    private record Row(@Nullable CategoryView category, @Nullable QuestlineView questline, int height) {
    }

    final BookSearch search;
    private final BookUi ui;
    private final BookFrame frame;
    private final QuestCanvas canvas;
    private final Runnable showHome;
    private final Consumer<Identifier> openQuestline;
    private final Consumer<Identifier> openQuest;
    private final Consumer<List<Component>> tooltip;
    private double scroll;
    private int contentHeight;

    /**
     * @param openQuestline shows a questline's graph
     * @param openQuest     selects a quest found by the search
     * @param tooltip       receives the tooltip of the hovered control
     */
    BookSidebar(BookUi ui, BookFrame frame, QuestCanvas canvas, Consumer<@Nullable GuiEventListener> setFocused, Runnable showHome,
                Consumer<Identifier> openQuestline, Consumer<Identifier> openQuest, Consumer<List<Component>> tooltip) {
        this.ui = ui;
        this.frame = frame;
        this.canvas = canvas;
        this.showHome = showHome;
        this.openQuestline = openQuestline;
        this.openQuest = openQuest;
        this.tooltip = tooltip;
        this.search = new BookSearch(ui, frame, setFocused, () -> scroll = 0);
        this.scroll = BookSession.sidebarScroll;
    }

    /** Keeps the scroll position for the next time the book opens. */
    void saveScroll() {
        BookSession.sidebarScroll = scroll;
    }

    void scroll(double amount) {
        scroll -= amount * 14;
    }

    // ------------------------------------------------------------------ rendering

    void render(GuiGraphicsExtractor graphics, @Nullable Identifier selected) {
        graphics.blitSprite(GuiPipeline.TEXTURED, Theme.sprite(ThemeSprite.INSET), frame.sideX0, frame.sideY0,
                frame.sideX1 - frame.sideX0, frame.sideY1 - frame.sideY0);
        search.place();
        search.render(graphics);

        int listTop = frame.sideY0 + search.height() + 3;
        String query = search.normalizedQuery();
        if (!query.isEmpty()) {
            renderSearchResults(graphics, search.matches(query), listTop, selected);
            return;
        }
        renderHomeEntry(graphics, frame.sideX0 + 3, listTop + ENTRY_GAP, frame.sideX1 - 3);
        listTop = listTop() - 1;
        graphics.fill(frame.sideX0 + 5, listTop, frame.sideX1 - 5, listTop + 1, Theme.color(ThemeColor.SIDEBAR_SEPARATOR));
        listTop += 1;
        List<Row> rows = buildRows();
        int totalHeight = ENTRY_GAP;
        for (Row row : rows) {
            totalHeight += row.height() + ENTRY_GAP;
        }
        contentHeight = totalHeight;
        int view = frame.sideY1 - listTop - 2;
        boolean scrollable = clampScroll(view);

        beginList(graphics, listTop);
        int x0 = frame.sideX0 + 3;
        int x1 = frame.sideX1 - 3 - (scrollable ? 4 : 0);
        int y = listTop + ENTRY_GAP - (int) scroll;
        for (Row row : rows) {
            if (y + row.height() >= listTop && y <= frame.sideY1) {
                if (row.category() != null) {
                    renderCategoryHeader(graphics, row.category(), x0, y, x1);
                } else if (row.questline() != null) {
                    renderEntry(graphics, row.questline(), x0, y, x1);
                }
            }
            y += row.height() + ENTRY_GAP;
        }
        endList(graphics);

        if (scrollable) {
            Scrollbar.render(graphics, Scrollbar.SIDEBAR, frame.sideX1 - 6, listTop, listTop + view, contentHeight, scroll);
        }
    }

    /** Keeps the scroll inside the content; returns whether the content is taller than the view. */
    private boolean clampScroll(int view) {
        scroll = Math.clamp(scroll, 0, Math.max(0, contentHeight - view));
        return contentHeight > view;
    }

    private void beginList(GuiGraphicsExtractor graphics, int listTop) {
        graphics.enableScissor(frame.sideX0 + 2, listTop, frame.sideX1 - 2, frame.sideY1 - 2);
        ui.clip(frame.sideX0 + 2, listTop, frame.sideX1 - 2, frame.sideY1 - 2);
    }

    private void endList(GuiGraphicsExtractor graphics) {
        ui.unclip();
        graphics.disableScissor();
    }

    private void renderSearchResults(GuiGraphicsExtractor graphics, List<QuestView> matches, int listTop, @Nullable Identifier selected) {
        int rowHeight = Math.max(20, ui.fontHeight() + 11);
        contentHeight = ENTRY_GAP + matches.size() * (rowHeight + ENTRY_GAP);
        boolean scrollable = clampScroll(frame.sideY1 - listTop - 2);

        beginList(graphics, listTop);
        int x0 = frame.sideX0 + 3;
        int x1 = frame.sideX1 - 3 - (scrollable ? 4 : 0);
        if (matches.isEmpty()) {
            for (FormattedCharSequence line : ui.wrap(Component.translatable("questlines.screen.no_matches"), x1 - x0 - 4, 3)) {
                ui.centeredText(graphics, line, (x0 + x1) / 2, listTop + 12, Theme.color(ThemeColor.SIDEBAR_MUTED));
                listTop += ui.lineHeight();
            }
        } else {
            int y = listTop + ENTRY_GAP - (int) scroll;
            for (QuestView quest : matches) {
                if (y + rowHeight >= listTop && y <= frame.sideY1) {
                    renderSearchResult(graphics, quest, x0, y, x1, rowHeight, quest.id().equals(selected));
                }
                y += rowHeight + ENTRY_GAP;
            }
        }
        endList(graphics);
    }

    private void renderSearchResult(GuiGraphicsExtractor graphics, QuestView quest, int x0, int y, int x1, int rowHeight, boolean current) {
        boolean hovered = ui.clickable(graphics, x0, y, x1, y + rowHeight, BookNarration.node(quest), () -> {
            search.unfocus();
            openQuest.accept(quest.id());
        });
        graphics.blitSprite(GuiPipeline.TEXTURED, entrySprite(current, hovered), x0, y, x1 - x0, rowHeight);
        QuestState state = ClientQuestData.state(quest.id());
        BookUi.badge(graphics, Theme.badge(state, state == QuestState.COMPLETED && !quest.autoClaim()), x0 + 2, y + rowHeight / 2 - 4, 9);
        ui.text(graphics, ui.ellipsize(quest.title(), x1 - x0 - 17), x0 + 13, y + (rowHeight - ui.fontHeight() + 1) / 2,
                entryTextColor(current), !current && Theme.flag(ThemeMetric.TEXT_SHADOW));
    }

    private void renderCategoryHeader(GuiGraphicsExtractor graphics, CategoryView category, int x0, int y, int x1) {
        boolean collapsed = BookSession.isCategoryCollapsed(category.id(), category.collapsedByDefault());
        int height = categoryHeight();
        boolean hovered = ui.clickable(graphics, x0, y, x1, y + height,
                Component.translatable(collapsed ? "questlines.narration.category_collapsed" : "questlines.narration.category_expanded", category.title()),
                () -> BookSession.toggleCategory(category.id(), category.collapsedByDefault()));
        if (hovered) {
            graphics.fill(x0, y, x1, y + height, Theme.color(ThemeColor.SIDEBAR_HOVER));
        }
        String arrow = collapsed ? "▸ " : "▾ ";
        Component label = Component.literal(arrow).append(category.title().copy().withStyle(ChatFormatting.BOLD));
        boolean dot = collapsed && ClientQuestData.questlines().stream()
                .anyMatch(line -> line.category().filter(category.id()::equals).isPresent() && NewMarkers.hasUnviewed(line.id()));
        ui.text(graphics, ui.ellipsize(label, x1 - x0 - 6 - (dot ? 10 : 0)), x0 + 3, y + 4, Theme.color(ThemeColor.CATEGORY_TEXT),
                Theme.flag(ThemeMetric.TEXT_SHADOW));
        if (dot) {
            QuestBookScreen.newDot(graphics, x1 - 10, y + 4);
        }
        graphics.fill(x0 + 2, y + height - 1, x1 - 2, y + height, Theme.color(ThemeColor.SIDEBAR_SEPARATOR));
    }

    private void renderHomeEntry(GuiGraphicsExtractor graphics, int x0, int y, int x1) {
        boolean current = BookSession.home;
        int height = homeHeight();
        boolean hovered = ui.clickable(graphics, x0, y, x1, y + height, Component.translatable("questlines.screen.home"), showHome);
        graphics.blitSprite(GuiPipeline.TEXTURED, entrySprite(current, hovered), x0, y, x1 - x0, height);
        graphics.fakeItem(HOME_ICON, x0 + 2, y + (height - 16) / 2);
        Component label = Component.translatable("questlines.screen.home");
        ui.text(graphics, ui.ellipsize(label, x1 - x0 - 26), x0 + 22, y + (height - ui.fontHeight() + 1) / 2,
                entryTextColor(current), !current && Theme.flag(ThemeMetric.TEXT_SHADOW));
        if (hovered) {
            tooltip.accept(List.of(Component.translatable("questlines.screen.home_tooltip", BookKeys.HOME.label())));
        }
    }

    private void renderEntry(GuiGraphicsExtractor graphics, QuestlineView line, int x0, int y, int x1) {
        boolean current = !BookSession.home && line.id().equals(canvas.questline());
        int height = entryHeight(line);
        boolean hovered = ui.clickable(graphics, x0, y, x1, y + height, narration(line), () -> openQuestline.accept(line.id()));
        graphics.blitSprite(GuiPipeline.TEXTURED, entrySprite(current, hovered), x0, y, x1 - x0, height);

        graphics.fakeItem(icon(line), x0 + 4, y + 4);

        int badgeWidth = renderClaimCount(graphics, ClientQuestData.claimable(line.id()), y, x1);
        if (NewMarkers.hasUnviewed(line.id())) {
            QuestBookScreen.newDot(graphics, x1 - badgeWidth - 10, y + 5);
            badgeWidth += 9;
        }

        int textX = x0 + 24;
        List<FormattedCharSequence> title = entryTitle(line, x1, badgeWidth);
        int ty = y + 4;
        for (FormattedCharSequence part : title) {
            ui.text(graphics, part, textX, ty, entryTextColor(current), !current && Theme.flag(ThemeMetric.TEXT_SHADOW));
            ty += ui.lineHeight();
        }

        List<QuestView> quests = ClientQuestData.questsIn(line.id());
        int done = doneCount(quests);
        float fraction = quests.isEmpty() ? 0 : (float) done / quests.size();
        GuiUtil.progressBar(graphics, textX, y + entryBarOffset(title.size()), x1 - textX - 5, 3, fraction,
                current ? Theme.color(ThemeColor.BAR_BACKGROUND) : Theme.color(ThemeColor.SIDEBAR_BAR_BACKGROUND),
                done == quests.size() && !quests.isEmpty() ? Theme.color(ThemeColor.BAR_DONE) : Theme.color(ThemeColor.GOLD));
    }

    /** The gold claim count at the right of an entry; returns the width it takes, 0 without claimable quests. */
    private int renderClaimCount(GuiGraphicsExtractor graphics, int claimable, int y, int x1) {
        if (claimable <= 0) {
            return 0;
        }
        String text = String.valueOf(claimable);
        int width = ui.font.width(text) + 6;
        int bx = x1 - width - 4;
        graphics.fill(bx - 1, y + 4, bx + width + 1, y + 14, Theme.color(ThemeColor.OUTLINE));
        graphics.fill(bx, y + 3, bx + width, y + 15, Theme.color(ThemeColor.OUTLINE));
        GuiUtil.pill(graphics, ui.font, text, bx, y + 4, Theme.color(ThemeColor.GOLD), Theme.color(ThemeColor.BUTTON_GOLD_TEXT));
        return width + 3;
    }

    private static Identifier entrySprite(boolean current, boolean hovered) {
        return Theme.sprite(current ? ThemeSprite.ENTRY_SELECTED : hovered ? ThemeSprite.ENTRY_HOVERED : ThemeSprite.ENTRY);
    }

    private static int entryTextColor(boolean current) {
        return current ? Theme.color(ThemeColor.ENTRY_TEXT_SELECTED) : Theme.color(ThemeColor.ENTRY_TEXT);
    }

    private static int doneCount(List<QuestView> quests) {
        int done = 0;
        for (QuestView quest : quests) {
            if (ClientQuestData.state(quest.id()).isDone()) {
                done++;
            }
        }
        return done;
    }

    private static Component narration(QuestlineView line) {
        List<QuestView> quests = ClientQuestData.questsIn(line.id());
        return Component.translatable("questlines.narration.questline", line.title(), doneCount(quests), quests.size());
    }

    private static ItemStack icon(QuestlineView line) {
        return ClientQuestData.questlineIcon(line).map(GuiUtil::icon).orElse(QuestBookScreen.FALLBACK_ICON);
    }

    // ------------------------------------------------------------------ rows and sizes at the text scale

    /** Questlines without a category first, then each category with its questlines unless it is collapsed. */
    private List<Row> buildRows() {
        List<Row> rows = new ArrayList<>();
        List<QuestlineView> lines = ClientQuestData.questlines();
        for (QuestlineView line : lines) {
            if (line.category().isEmpty()) {
                rows.add(new Row(null, line, entryHeight(line)));
            }
        }
        for (CategoryView category : ClientQuestData.categories()) {
            List<QuestlineView> members = new ArrayList<>();
            for (QuestlineView line : lines) {
                if (line.category().isPresent() && line.category().get().equals(category.id())) {
                    members.add(line);
                }
            }
            if (members.isEmpty()) {
                continue;
            }
            rows.add(new Row(category, null, categoryHeight()));
            if (!BookSession.isCategoryCollapsed(category.id(), category.collapsedByDefault())) {
                for (QuestlineView line : members) {
                    rows.add(new Row(null, line, entryHeight(line)));
                }
            }
        }
        return rows;
    }

    /** Height of a category header: 15 at the normal text size. */
    private int categoryHeight() {
        return Math.max(CATEGORY_HEIGHT, ui.fontHeight() + 6);
    }

    /** Height of the Home entry: 20 at the normal text size, never less than its icon. */
    private int homeHeight() {
        return Math.max(HOME_HEIGHT, ui.fontHeight() + 11);
    }

    /** Top of the scrolling questline list, below the search box, the Home entry and the separator. */
    private int listTop() {
        return frame.sideY0 + search.height() + 3 + ENTRY_GAP + homeHeight() + 2;
    }

    /**
     * A questline's title as drawn in its entry: one line cut with an ellipsis, or at an enlarged text size up to two
     * lines, so a bigger font does not leave only the first few letters.
     */
    private List<FormattedCharSequence> entryTitle(QuestlineView line, int x1, int badgeWidth) {
        int textWidth = x1 - (frame.sideX0 + 3 + 24) - 4 - badgeWidth;
        if (!ui.enlarged()) {
            return List.of(ui.ellipsize(line.title(), textWidth));
        }
        return ui.wrap(line.title(), textWidth, 2);
    }

    /** The progress bar sits under the title: 15 below the entry top at the normal text size. */
    private int entryBarOffset(int titleLines) {
        return 4 + (titleLines - 1) * ui.lineHeight() + ui.fontHeight() + 2;
    }

    private int entryHeight(QuestlineView line) {
        if (!ui.enlarged()) {
            return ENTRY_HEIGHT;
        }
        // Measured at the narrowest the title can get (with the scroll bar), so it never needs more lines than this.
        int lines = entryTitle(line, frame.sideX1 - 7, entryBadgeWidth(line)).size();
        return Math.max(ENTRY_HEIGHT, entryBarOffset(lines) + 9);
    }

    /** Width the claim count and new dot take at the right of an entry, as {@link #renderEntry} lays them out. */
    private int entryBadgeWidth(QuestlineView line) {
        int width = 0;
        int claimable = ClientQuestData.claimable(line.id());
        if (claimable > 0) {
            width += ui.font.width(String.valueOf(claimable)) + 9;
        }
        if (NewMarkers.hasUnviewed(line.id())) {
            width += 9;
        }
        return width;
    }

    // ------------------------------------------------------------------ tooltip

    /** The description of the questline entry under the mouse, or null where there is none or a search is shown. */
    @Nullable List<Component> tooltip(int mouseX, int mouseY) {
        if (!search.query().isBlank() || !GuiUtil.inside(mouseX, mouseY, frame.sideX0, frame.sideY0 + search.height() + 3, frame.sideX1, frame.sideY1)) {
            return null;
        }
        QuestlineView line = entryAt(mouseY);
        if (line == null || line.description().isEmpty()) {
            return null;
        }
        List<Component> lines = new ArrayList<>();
        lines.add(line.title());
        for (Component description : TranslatedLines.expand(line.description(), line.id())) {
            lines.add(description.copy().withStyle(ChatFormatting.GRAY));
        }
        return lines;
    }

    private @Nullable QuestlineView entryAt(double mouseY) {
        double y = listTop() + ENTRY_GAP - scroll;
        for (Row row : buildRows()) {
            if (mouseY >= y && mouseY <= y + row.height()) {
                return row.questline();
            }
            y += row.height() + ENTRY_GAP;
        }
        return null;
    }
}
