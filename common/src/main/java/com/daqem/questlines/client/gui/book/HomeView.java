package com.daqem.questlines.client.gui.book;

import com.daqem.questlines.client.data.ClientQuestData;
import com.daqem.questlines.client.gui.GuiUtil;
import com.daqem.questlines.client.gui.Theme;
import com.daqem.questlines.client.gui.theme.ThemeColor;
import com.daqem.questlines.client.gui.theme.ThemeSprite;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.network.view.QuestlineView;
import com.daqem.questlines.progress.QuestState;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The "What's next" landing page: a short summary of the book and cards for the quests worth doing next. Clicking a
 * card opens the quest in its questline.
 */
final class HomeView {

    private static final int CARD_WIDTH = 150;
    private static final int CARD_HEIGHT = 30;
    private static final int GAP = 5;
    private static final int PAD = 8;

    private final BookUi ui;
    private final ColumnScroll scroll = new ColumnScroll();
    /** Quest under the cursor this frame, for the tooltip. */
    @Nullable QuestView hovered;
    /** Quests whose cards were drawn this frame. */
    final List<Identifier> onScreen = new ArrayList<>();

    HomeView(BookUi ui) {
        this.ui = ui;
    }

    void scroll(double amount, int viewHeight) {
        scroll.scroll(amount, viewHeight);
    }

    void render(GuiGraphicsExtractor graphics, int x0, int y0, int x1, int y1, List<WhatsNext.Section> sections,
                WhatsNext.Summary summary, Consumer<QuestView> open) {
        hovered = null;
        onScreen.clear();
        graphics.blitSprite(GuiPipeline.TEXTURED, Theme.sprite(ThemeSprite.PAPER), x0, y0, x1 - x0, y1 - y0);
        int top = y0 + 3;
        int bottom = y1 - 22;
        scroll.begin(graphics, ui, x0, top, x1, bottom);

        int left = x0 + PAD;
        int right = x1 - PAD - (scroll.overflows(bottom - top) ? 4 : 0);
        int y = top + 4 - scroll.offset();
        y += renderSummary(graphics, left, y, right, summary);

        if (sections.isEmpty()) {
            Component text = Component.translatable(summary.total() > 0 && summary.done() >= summary.total()
                    ? "questlines.home.all_done" : "questlines.home.empty");
            for (var line : ui.split(text, right - left - 20)) {
                ui.centeredText(graphics, line, (left + right) / 2, y + 16, Theme.color(ThemeColor.TEXT_MUTED));
                y += ui.lineHeight();
            }
            y += 20;
        }
        // Cards get wider with the text so that a title still fits; fewer columns rather than overlapping text.
        int minCard = Math.round(CARD_WIDTH * Math.max(1.0F, ui.textScale()));
        int columns = Math.max(1, (right - left + GAP) / (minCard + GAP));
        int cardWidth = (right - left - GAP * (columns - 1)) / columns;
        for (WhatsNext.Section section : sections) {
            Component title = Component.translatable(section.kind().key).withStyle(ChatFormatting.BOLD);
            ui.text(graphics, ui.ellipsize(title, right - left), left, y + 2, Theme.color(ThemeColor.TEXT_DARK), false);
            int titleWidth = ui.width(title) + 4;
            int lineY = y + 2 + ui.fontHeight() / 2;
            if (left + titleWidth < right) {
                graphics.fill(left + titleWidth, lineY, right, lineY + 1, Theme.color(ThemeColor.PAPER_LINE));
            }
            y += ui.fontHeight() + 5;
            List<QuestView> quests = section.quests();
            int cardHeight = cardHeight(quests, cardWidth, section.kind());
            for (int i = 0; i < quests.size(); i++) {
                int column = i % columns;
                int cx = left + column * (cardWidth + GAP);
                int cy = y + (i / columns) * (cardHeight + GAP);
                if (cy + cardHeight >= top && cy <= bottom) {
                    renderCard(graphics, quests.get(i), section.kind(), cx, cy, cx + cardWidth, cardHeight, open);
                }
            }
            y += ((quests.size() + columns - 1) / columns) * (cardHeight + GAP) + 6;
        }
        scroll.end(graphics, ui, x1, top, bottom, y + scroll.offset() - top);
    }

    /** The book summary at the top; returns its height (36 at the normal text size). */
    private int renderSummary(GuiGraphicsExtractor graphics, int left, int y, int right, WhatsNext.Summary summary) {
        Component title = Component.translatable("questlines.home.title").withStyle(ChatFormatting.BOLD);
        ui.text(graphics, ui.ellipsize(title, right - left), left, y, Theme.color(ThemeColor.TEXT_DARK), false);
        Component counts = Component.translatable("questlines.home.counts", summary.claimable(), summary.active(), summary.available());
        int countsWidth = ui.width(counts);
        int rowY = y + ui.lineHeight() + 2;
        if (left + ui.width(title) + 10 + countsWidth <= right) {
            ui.text(graphics, counts.getVisualOrderText(), right - countsWidth, y, Theme.color(ThemeColor.TEXT_MUTED), false);
        } else if (ui.enlarged()) {
            // No room beside the title: the counts get a line of their own instead of disappearing.
            ui.text(graphics, ui.ellipsize(counts, right - left), left, rowY, Theme.color(ThemeColor.TEXT_MUTED), false);
            rowY += ui.lineHeight() + 2;
        }
        Component progress = Component.translatable("questlines.home.progress", summary.done(), summary.total());
        ui.text(graphics, ui.ellipsize(progress, right - left), left, rowY, Theme.color(ThemeColor.TEXT_MUTED), false);
        float fraction = summary.total() == 0 ? 0 : (float) summary.done() / summary.total();
        int barX = left + ui.width(progress) + 6;
        if (right - barX > 20) {
            GuiUtil.progressBar(graphics, barX, rowY + (ui.fontHeight() - 4) / 2, right - barX, 4, fraction, Theme.color(ThemeColor.BAR_BACKGROUND),
                    fraction >= 1 ? Theme.color(ThemeColor.BAR_DONE) : Theme.color(ThemeColor.GOLD));
        }
        int separator = rowY + ui.fontHeight() + 5;
        graphics.fill(left, separator, right, separator + 1, Theme.color(ThemeColor.PAPER_EDGE));
        return separator + 10 - y;
    }

    /** Lines a card's title takes: one, or at an enlarged text size up to two. */
    private List<FormattedCharSequence> cardTitle(QuestView quest, int width) {
        return ui.enlarged() ? ui.wrap(quest.title(), width, 2) : List.of(ui.ellipsize(quest.title(), width));
    }

    /** Height of the cards of a section: 30 at the normal text size, taller when a title takes two lines. */
    private int cardHeight(List<QuestView> quests, int cardWidth, WhatsNext.Kind kind) {
        int lines = 1;
        if (ui.enlarged()) {
            // The same width renderCard leaves the title next to the claim pill or the new dot.
            int badge = kind == WhatsNext.Kind.CLAIMABLE ? claimWidth() : kind == WhatsNext.Kind.NEW ? 9 : 0;
            int textWidth = cardWidth - 5 - 20 - 5 - 4 - badge;
            for (QuestView quest : quests) {
                lines = Math.max(lines, cardTitle(quest, textWidth).size());
            }
        }
        return Math.max(CARD_HEIGHT, 5 + (lines - 1) * ui.lineHeight() + ui.lineHeight() + 2 + ui.fontHeight() + 4);
    }

    private int claimWidth() {
        return ui.font.width(Component.translatable("questlines.home.claim").getString()) + 10;
    }

    private void renderCard(GuiGraphicsExtractor graphics, QuestView quest, WhatsNext.Kind kind, int x0, int y, int x1, int height,
                            Consumer<QuestView> open) {
        onScreen.add(quest.id());
        boolean hover = ui.clickable(graphics, x0, y, x1, y + height, BookNarration.node(quest), () -> open.accept(quest));
        if (ui.hovered(x0, y, x1, y + height)) {
            hovered = quest;
        }
        graphics.fill(x0, y, x1, y + height, hover ? Theme.color(ThemeColor.GOLD) : Theme.color(ThemeColor.PAPER_EDGE));
        graphics.fill(x0 + 1, y + 1, x1 - 1, y + height - 1, hover ? Theme.color(ThemeColor.HIGHLIGHT_BACKGROUND) : Theme.color(ThemeColor.CARD));

        QuestState state = ClientQuestData.state(quest.id());
        int node = 20;
        int nx = x0 + 5;
        int ny = y + (height - node) / 2;
        BookUi.questNode(graphics, quest, state, nx, ny, node, 0.75F);

        int textX = nx + node + 5;
        int badge = 0;
        if (kind == WhatsNext.Kind.CLAIMABLE) {
            String claim = Component.translatable("questlines.home.claim").getString();
            badge = ui.font.width(claim) + 6;
            GuiUtil.pill(graphics, ui.font, claim, x1 - badge - 4, y + 4, Theme.color(ThemeColor.GOLD), Theme.color(ThemeColor.BUTTON_GOLD_TEXT));
            badge += 4;
        } else if (kind == WhatsNext.Kind.NEW) {
            QuestBookScreen.newDot(graphics, x1 - 9, y + 4);
            badge = 9;
        }
        int textWidth = x1 - textX - 4;
        List<FormattedCharSequence> title = cardTitle(quest, textWidth - badge);
        int lineY = y + 5;
        for (var part : title) {
            ui.text(graphics, part, textX, lineY, Theme.color(ThemeColor.TEXT_DARK), false);
            lineY += ui.lineHeight();
        }
        int subY = lineY + 2;

        QuestlineView line = ClientQuestData.questline(quest.questline());
        Component lineTitle = line != null ? line.title() : Component.literal(quest.questline().getPath());
        float progress = QuestCanvas.progress(quest);
        if (state == QuestState.ACTIVE && progress > 0) {
            String pct = Math.round(progress * 100) + "%";
            int pctWidth = ui.width(pct);
            int barWidth = Math.min(50, textWidth - pctWidth - 4);
            int lineWidth = textWidth - barWidth - pctWidth - 10;
            if (lineWidth > 0) {
                ui.text(graphics, ui.ellipsize(lineTitle, lineWidth), textX, subY, Theme.color(ThemeColor.TEXT_MUTED), false);
            }
            int bx = x1 - 4 - pctWidth - 3 - barWidth;
            if (barWidth > 0) {
                GuiUtil.progressBar(graphics, bx, subY + 3, barWidth, 3, progress, Theme.color(ThemeColor.BAR_BACKGROUND), Theme.color(ThemeColor.BAR_FILL));
            }
            ui.text(graphics, pct, x1 - 4 - pctWidth, subY, Theme.color(ThemeColor.TEXT_MUTED));
        } else {
            ui.text(graphics, ui.ellipsize(lineTitle, textWidth), textX, subY, Theme.color(ThemeColor.TEXT_MUTED), false);
        }
    }
}
