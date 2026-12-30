package com.daqem.questlines.client.gui.packmaker;

import com.daqem.questlines.client.data.ClientQuestData;
import com.daqem.questlines.client.gui.GuiUtil;
import com.daqem.questlines.client.gui.Theme;
import com.daqem.questlines.client.gui.book.BookUi;
import com.daqem.questlines.client.gui.book.QuestCanvas;
import com.daqem.questlines.client.gui.theme.ThemeColor;
import com.daqem.questlines.network.ServerboundPackmakerPacket.PlaytestControl;
import com.daqem.questlines.network.ServerboundPackmakerPacket.PlaytestOp;
import com.daqem.questlines.network.view.ObjectiveView;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.progress.QuestState;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Locale;

/**
 * Playtest controls in the quest book (FEATURES.md §7.5). For editors outside playtest: a "Playtest" button next to
 * "Edit". While playtesting: a gold frame around the canvas, a bar with "Leave playtest" and "Reset all" at the
 * canvas's bottom left, and for the selected quest a box with Unlock / Complete / Reset and a progress slider per
 * objective. Everything goes to the server, which applies it to the sandbox only.
 *
 * <p>Layout ({@link PlaytestLayout}): the bar sits just above the canvas toolbar, its buttons drawn at the text scale
 * and wrapping like the toolbar's, keeping clear of the Edit button, the minimap and the detail panel; the quest box
 * ends 4 above the bar, with its buttons (44 wide, 2 apart, starting 4 in) on its last row, 14 high, 4 above its
 * bottom. At 1x on a 480x270 GUI with the detail panel open: "Leave playtest" at x 138, y 219..234 (the toolbar
 * row below it at y 237..252), the box ending at y 215.</p>
 */
public final class PlaytestPanel {

    private static final int MAX_OBJECTIVES = 5;
    static final int BOX_WIDTH = 142;
    /** Narrowest the quest box may get, and the least room the banner text needs at 1x ("Playtest: s..."). */
    private static final int MIN_BOX = 100;
    private static final int MIN_BANNER = 50;

    private PlaytestPanel() {
    }

    /**
     * Draws the Playtest button next to Edit, or while playtesting the bar and the selected quest's box.
     *
     * @param quest     the quest of the open detail panel, or null
     * @param editX     the left edge of the Edit button, or -1 when it is hidden
     * @param barBottom bottom edge for the playtest bar: just above the canvas toolbar
     * @param top       highest the quest box may reach: below the filter chips
     * @param obstacles rectangles {x0, y0, x1, y1} the controls must keep clear of (the Edit button, the minimap)
     * @param scaled    whether the bar's labels follow the text scale; false where enlarged labels do not fit
     * @return the rectangles of the drawn playtest controls, for tests
     */
    public static List<int[]> render(BookUi ui, GuiGraphicsExtractor graphics, QuestCanvas canvas, @Nullable QuestView quest, int editX,
                              int barBottom, int top, List<int[]> obstacles, boolean scaled) {
        Font font = ui.font;
        if (!PackmakerClient.playtesting()) {
            // 14 high at 1x like it always was; with other text sizes as high as the Edit button next to it.
            int height = ui.textScale() == 1.0F ? 14 : ui.buttonHeight();
            if (editX >= 0) {
                Component label = Component.translatable("questlines.playtest.button");
                int w = ui.buttonWidth(label);
                int x = editX - w - 2;
                int y = canvas.y1 - 5 - height;
                if (ui.scaledButton(graphics, x, y, w, height, label, BookUi.Style.SLATE, true,
                        () -> PackmakerClient.playtest(PlaytestControl.of(PlaytestOp.START)))) {
                    graphics.setTooltipForNextFrame(font, Component.translatable("questlines.playtest.button.tooltip"), ui.mouseX, ui.mouseY);
                }
                return List.of(new int[]{x, y, x + w, y + height});
            }
            return List.of();
        }
        graphics.outline(canvas.x0, canvas.y0, canvas.x1 - canvas.x0, canvas.y1 - canvas.y0, Theme.color(ThemeColor.GOLD));
        PlaytestLayout layout = layout(ui, canvas, quest, barBottom, top, obstacles, scaled);
        int barHeight = layout.height();
        int[] leaveBox = layout.buttons()[0];
        int[] resetBox = layout.buttons()[1];
        ui.button(scaled, graphics, leaveBox[0], leaveBox[1], leaveBox[2], barHeight, Component.translatable("questlines.playtest.leave"),
                BookUi.Style.GOLD, true, () -> PackmakerClient.playtest(PlaytestControl.of(PlaytestOp.STOP)));
        ui.button(scaled, graphics, resetBox[0], resetBox[1], resetBox[2], barHeight, Component.translatable("questlines.playtest.reset_all"),
                BookUi.Style.SLATE, true, () -> PackmakerClient.playtest(PlaytestControl.of(PlaytestOp.RESET_ALL)));
        int[] banner = layout.banner();
        float scale = scaled ? ui.textScale() : 1.0F;
        int minBanner = Math.round(MIN_BANNER * scale);
        if (banner[2] > minBanner) {
            Component text = Component.translatable("questlines.playtest.banner");
            FormattedCharSequence shown = GuiUtil.ellipsize(font, text, Math.max(1, (int) ((banner[2] - 4) / scale)));
            int textWidth = Math.round(font.width(shown) * scale);
            graphics.fill(banner[0] - 2, banner[1] + 1, banner[0] + Math.min(banner[2], textWidth + 4), banner[1] + barHeight - 1,
                    Theme.color(ThemeColor.CARD));
            int textY = banner[1] + (barHeight - Math.round(8 * scale)) / 2;
            if (scaled) {
                ui.text(graphics, shown, banner[0], textY, Theme.color(ThemeColor.GOLD_DARK), false);
            } else {
                graphics.text(font, shown, banner[0], textY, Theme.color(ThemeColor.GOLD_DARK), false);
            }
        }
        int[] box = layout.box();
        if (quest != null && box != null) {
            renderQuest(ui, graphics, font, quest, objectives(quest), box);
        }
        return layout.rectangles(minBanner);
    }

    private static List<ObjectiveView> objectives(QuestView quest) {
        return quest.objectives().subList(0, Math.min(MAX_OBJECTIVES, quest.objectives().size()));
    }

    /** Where the playtest bar and the quest box go; see {@link #render} for the parameters. */
    public static PlaytestLayout layout(BookUi ui, QuestCanvas canvas, @Nullable QuestView quest, int barBottom, int top, List<int[]> obstacles,
                                 boolean scaled) {
        int boxHeight = quest == null ? 0 : 4 + 11 + objectives(quest).size() * 12 + 16 + 4;
        int[] widths = {ui.buttonWidth(Component.translatable("questlines.playtest.leave"), scaled),
                ui.buttonWidth(Component.translatable("questlines.playtest.reset_all"), scaled)};
        return PlaytestLayout.place(canvas.x0 + 5, top, barBottom, canvas.visibleX1 - 4, widths, ui.buttonHeight(scaled),
                quest == null ? 0 : BOX_WIDTH, boxHeight, MIN_BOX, obstacles);
    }

    private static void renderQuest(BookUi ui, GuiGraphicsExtractor graphics, Font font, QuestView quest, List<ObjectiveView> objectives,
                                    int[] box) {
        int x0 = box[0];
        int top = box[1];
        int x1 = box[2];
        int bottom = box[3];
        graphics.fill(x0, top, x1, bottom, Theme.color(ThemeColor.CARD));
        graphics.outline(x0, top, x1 - x0, bottom - top, Theme.color(ThemeColor.GOLD));
        QuestState state = ClientQuestData.state(quest.id());
        Component title = Component.translatable("questlines.playtest.quest", quest.title(),
                Component.translatable("questlines.screen.state." + state.name().toLowerCase(Locale.ROOT)));
        graphics.text(font, GuiUtil.ellipsize(font, title, x1 - x0 - 8), x0 + 4, top + 4, Theme.color(ThemeColor.TEXT_DARK), false);
        int y = top + 15;
        for (ObjectiveView objective : objectives) {
            renderObjective(ui, graphics, font, quest, objective, x0 + 4, y, x1 - 4);
            y += 12;
        }
        int bx = x0 + 4;
        int by = bottom - 18;
        ui.button(graphics, bx, by, 44, 14, Component.translatable("questlines.playtest.unlock"), BookUi.Style.SLATE,
                state == QuestState.LOCKED, () -> PackmakerClient.playtest(PlaytestControl.of(PlaytestOp.UNLOCK, quest.id())));
        boolean done = state == QuestState.COMPLETED || state == QuestState.CLAIMED;
        ui.button(graphics, bx + 46, by, 44, 14, Component.translatable("questlines.playtest.complete"), BookUi.Style.GOLD,
                !done, () -> PackmakerClient.playtest(PlaytestControl.of(PlaytestOp.COMPLETE, quest.id())));
        ui.button(graphics, bx + 92, by, 44, 14, Component.translatable("questlines.playtest.reset"), BookUi.Style.SLATE,
                true, () -> PackmakerClient.playtest(PlaytestControl.of(PlaytestOp.RESET, quest.id())));
    }

    /** "name  [-] [====    ] [+]": click the bar to set progress, or step with the buttons. */
    private static void renderObjective(BookUi ui, GuiGraphicsExtractor graphics, Font font, QuestView quest, ObjectiveView objective,
                                        int x0, int y, int x1) {
        int count = Math.max(1, objective.count());
        int value = Math.min(count, ClientQuestData.count(quest.id(), objective.id()));
        int labelW = Math.min(56, (x1 - x0) / 3);
        graphics.text(font, GuiUtil.ellipsize(font, objective.text(), labelW), x0, y + 1, Theme.color(ThemeColor.TEXT_MUTED), false);
        int barX0 = x0 + labelW + 14;
        int barX1 = x1 - 12;
        smallButton(ui, graphics, font, barX0 - 12, y, "-", () -> set(quest, objective, value - step(count)));
        smallButton(ui, graphics, font, barX1 + 2, y, "+", () -> set(quest, objective, value + step(count)));
        graphics.fill(barX0, y + 1, barX1, y + 9, Theme.color(ThemeColor.BAR_BACKGROUND));
        int fill = barX0 + (int) Math.round((barX1 - barX0) * (value / (double) count));
        graphics.fill(barX0, y + 1, fill, y + 9, Theme.color(value >= count ? ThemeColor.BAR_DONE : ThemeColor.BAR_FILL));
        Component label = objective.progress(value);
        graphics.text(font, label, (barX0 + barX1 - font.width(label)) / 2, y + 1, Theme.color(ThemeColor.TEXT_DARK), false);
        if (ui.clickable(graphics, barX0, y, barX1, y + 10, () -> {
            double t = Math.clamp((ui.mouseX - barX0) / (double) Math.max(1, barX1 - barX0), 0.0, 1.0);
            set(quest, objective, (int) Math.round(t * count));
        })) {
            graphics.setTooltipForNextFrame(font, Component.translatable("questlines.playtest.slider"), ui.mouseX, ui.mouseY);
        }
    }

    private static int step(int count) {
        return Math.max(1, count / 10);
    }

    private static void smallButton(BookUi ui, GuiGraphicsExtractor graphics, Font font, int x, int y, String text, Runnable action) {
        boolean hovered = ui.clickable(graphics, x, y, x + 10, y + 10, action);
        graphics.fill(x, y, x + 10, y + 10, Theme.color(hovered ? ThemeColor.SLOT_HIGHLIGHT : ThemeColor.BAR_BACKGROUND));
        graphics.text(font, text, x + (10 - font.width(text)) / 2 + 1, y + 1, Theme.color(ThemeColor.TEXT_DARK), false);
    }

    private static void set(QuestView quest, ObjectiveView objective, int value) {
        PackmakerClient.playtest(PlaytestControl.progress(quest.id(), objective.id(), Math.clamp(value, 0, Math.max(1, objective.count()))));
    }
}
