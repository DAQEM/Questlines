package com.daqem.questlines.client.gui.book;

import com.daqem.questlines.client.data.ClientQuestData;
import com.daqem.questlines.client.gui.GuiUtil;
import com.daqem.questlines.client.gui.Theme;
import com.daqem.questlines.client.gui.theme.ThemeSprite;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.progress.QuestState;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Side panel with the details of the selected quest: description, objectives, rewards and actions. The panel owns its
 * bounds, scrolling and hover state; each part of its content is drawn by its own section.
 */
final class QuestDetailPanel {

    private static final int PAD = 8;

    /**
     * The quest drawn this frame and the content column it is drawn in.
     *
     * @param left  left edge of the column
     * @param width width of the column
     */
    record Frame(GuiGraphicsExtractor graphics, QuestView quest, QuestState state, int left, int width) {
    }

    /** The screen's back and forward history through opened quests, for the arrows in the corner. */
    record History(BooleanSupplier canGoBack, BooleanSupplier canGoForward, Runnable goBack, Runnable goForward) {
    }

    private final BookUi ui;
    private final DetailHeaderButtons buttons;
    private final DetailOverview overview;
    private final DetailObjectives objectives;
    private final DetailRewards rewards;
    private final DetailFooter actions;
    int x0;
    int y0;
    int x1;
    int y1;
    /** Right edge of the canvas; the panel is cut off there while it slides in or out. */
    private int clipX1;
    private double scroll;
    private int contentHeight;
    private @Nullable Identifier shown;
    /** Item under the cursor this frame, shown as a tooltip by the screen. */
    @Nullable ItemStack hoveredStack;
    /** Number of icons the hovered slot cycles through (0 or 1 when it does not cycle). */
    int hoveredCycleSize;
    /** Text tooltip under the cursor this frame (icon buttons), shown by the screen. */
    @Nullable Component hoveredTooltip;
    /** Height of the footer this frame: the action row, or a thin margin when the quest has no action. */
    private int footer;

    QuestDetailPanel(BookUi ui, Consumer<Identifier> openQuest, Consumer<Identifier> openQuestline, Runnable close, History history) {
        this.ui = ui;
        DetailColumn column = new DetailColumn(ui, stack -> hoveredStack = stack);
        Consumer<Component> onTooltip = text -> hoveredTooltip = text;
        this.buttons = new DetailHeaderButtons(ui, close, history, onTooltip);
        this.overview = new DetailOverview(ui, column, openQuest, openQuestline, () -> scroll = 0);
        this.objectives = new DetailObjectives(ui, column, onTooltip, size -> hoveredCycleSize = size);
        this.rewards = new DetailRewards(ui, column, openQuest);
        this.actions = new DetailFooter(ui, rewards, onTooltip);
    }

    void setBounds(int x0, int y0, int x1, int y1, int clipX1) {
        this.x0 = x0;
        this.y0 = y0;
        this.x1 = x1;
        this.y1 = y1;
        this.clipX1 = clipX1;
    }

    boolean contains(double x, double y) {
        return GuiUtil.inside(x, y, x0, y0, Math.min(x1, clipX1), y1);
    }

    void scroll(double amount) {
        scroll = Math.clamp(scroll - amount * 12, 0, Math.max(0, contentHeight - viewHeight()));
    }

    private int viewHeight() {
        return y1 - y0 - footer - 4;
    }

    void render(GuiGraphicsExtractor graphics, QuestView quest) {
        if (!quest.id().equals(shown)) {
            shown = quest.id();
            scroll = 0;
            overview.reset();
            rewards.reset();
        }
        hoveredStack = null;
        hoveredCycleSize = 0;
        hoveredTooltip = null;
        QuestState state = ClientQuestData.state(quest.id());
        footer = DetailFooter.shows(quest, state) ? DetailFooter.HEIGHT : 3;
        int visibleX1 = Math.min(x1, clipX1);
        graphics.enableScissor(x0 - 4, y0, visibleX1, y1);
        // Soft shadow on the canvas so the panel reads as lying on top of it.
        graphics.fill(x0 - 3, y0 + 2, x0 - 2, y1 - 2, 0x18000000);
        graphics.fill(x0 - 2, y0 + 2, x0, y1 - 2, 0x30000000);
        graphics.blitSprite(GuiPipeline.TEXTURED, Theme.sprite(ThemeSprite.PAPER), x0, y0, x1 - x0, y1 - y0);

        Frame frame = new Frame(graphics, quest, state, x0 + PAD, x1 - x0 - PAD * 2);
        int contentTop = y0 + 3;
        int contentBottom = y1 - footer;
        renderScrolledContent(frame, contentTop, contentBottom, visibleX1);

        ui.clip(x0, y0, visibleX1, y1);
        Scrollbar.render(graphics, x1 - 5, contentTop, contentBottom, contentHeight, scroll);
        buttons.render(graphics, quest, state, x1, y0);
        if (footer == DetailFooter.HEIGHT) {
            actions.render(frame, y1 - DetailFooter.HEIGHT);
        }
        ui.unclip();
        graphics.disableScissor();
    }

    /** Draws the content clipped between {@code top} and {@code bottom}, shifted by the scroll, and measures its height. */
    private void renderScrolledContent(Frame frame, int top, int bottom, int visibleX1) {
        scroll = Math.clamp(scroll, 0, Math.max(0, contentHeight - viewHeight()));
        frame.graphics().enableScissor(x0 + 2, top, x1 - 2, bottom);
        ui.clip(x0 + 2, top, Math.min(x1 - 2, visibleX1), bottom);
        int start = top + 5 - (int) scroll;
        int end = renderContent(frame, start);
        contentHeight = end - start + 6;
        frame.graphics().disableScissor();
    }

    private int renderContent(Frame frame, int y) {
        y = overview.renderHeading(frame, y);
        if (frame.quest().detailsHidden()) {
            return overview.renderHiddenNotice(frame, y);
        }
        y = overview.renderStory(frame, y);
        y = objectives.render(frame, y);
        return rewards.render(frame, y);
    }
}
