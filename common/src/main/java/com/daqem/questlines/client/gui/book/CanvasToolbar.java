package com.daqem.questlines.client.gui.book;

import com.daqem.questlines.client.BookKeys;
import com.daqem.questlines.client.config.QuestlinesClientConfig;
import com.daqem.questlines.client.data.ClientQuestData;
import com.daqem.questlines.client.gui.QuestlinesScreens;
import com.daqem.questlines.client.gui.party.PartyScreen;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.network.view.QuestlineView;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The buttons along the bottom left of the canvas: Fit, Next quest, HUD editor, list or graph view, Minimap, Theme
 * (when there is more than one to pick) and Party. Labels follow the text scale; when they no longer fit next to each
 * other they wrap into rows growing upwards, never under the Edit button (see {@link #limit}).
 */
final class CanvasToolbar {

    private final BookUi ui;
    private final QuestCanvas canvas;
    private final ThemeMenu themeMenu;
    private final Supplier<BookNavigation.@Nullable NextTarget> nextTarget;
    private final Runnable jumpToNext;
    private final Runnable toggleListView;
    private final Consumer<List<Component>> tooltip;
    /** Rows, button boxes {x, y, width}, wrap edge and button height of the last frame, for tests. */
    private int rows = 1;
    private int[][] boxes = new int[0][];
    private int limit = Integer.MAX_VALUE;
    private int height = 14;

    /**
     * @param nextTarget the quest Next quest would open, or null when there is none
     * @param tooltip    receives the tooltip of the hovered button
     */
    CanvasToolbar(BookUi ui, QuestCanvas canvas, ThemeMenu themeMenu, Supplier<BookNavigation.@Nullable NextTarget> nextTarget,
                  Runnable jumpToNext, Runnable toggleListView, Consumer<List<Component>> tooltip) {
        this.ui = ui;
        this.canvas = canvas;
        this.themeMenu = themeMenu;
        this.nextTarget = nextTarget;
        this.jumpToNext = jumpToNext;
        this.toggleListView = toggleListView;
        this.tooltip = tooltip;
    }

    /** Shows or hides the minimap of the graph, a client setting. */
    static void toggleMinimap() {
        QuestlinesClientConfig.BOOK_SHOW_MINIMAP.set(!QuestlinesClientConfig.BOOK_SHOW_MINIMAP.get());
        QuestlinesClientConfig.CONFIG.save();
    }

    /** Labels of the buttons, left to right. */
    List<Component> labels() {
        List<Component> labels = new ArrayList<>(List.of(Component.translatable("questlines.screen.fit"),
                Component.translatable("questlines.screen.next_quest"), Component.translatable("questlines.screen.hud_editor"),
                Component.translatable(BookSession.listView ? "questlines.screen.view_graph" : "questlines.screen.view_list"),
                Component.translatable("questlines.screen.minimap")));
        if (ThemeMenu.options().size() > 1) {
            labels.add(Component.translatable("questlines.screen.theme"));
        }
        labels.add(Component.translatable("questlines.screen.party"));
        return labels;
    }

    /** Boxes {x, y, width} of the buttons, flowing in rows that grow upwards from the bottom of the canvas. */
    int[][] layout(List<Component> labels, int right, boolean scaled) {
        int[] widths = new int[labels.size()];
        for (int i = 0; i < widths.length; i++) {
            widths[i] = ui.buttonWidth(labels.get(i), scaled);
        }
        int bx = canvas.x0 + 5;
        int height = ui.buttonHeight(scaled);
        int bottom = canvas.y1 - 5 - height;
        FlowLayout.Slot[] slots = FlowLayout.flow(widths, 3, limit(right) - bx);
        int[][] boxes = new int[slots.length][];
        for (int i = 0; i < slots.length; i++) {
            boxes[i] = new int[]{bx + slots[i].x(), bottom - slots[i].row() * (height + 3), slots[i].width()};
        }
        return boxes;
    }

    /**
     * Right edge the toolbar wraps at. It always keeps clear of the Edit and Playtest buttons; enlarged labels also
     * stay inside the visible canvas (left of the detail panel) and left of the minimap. At the normal text size the
     * buttons under the detail panel stay where they were.
     */
    private int limit(int right) {
        if (!ui.enlarged()) {
            return right;
        }
        int limit = Math.min(right, canvas.visibleX1 - 5);
        if (!BookSession.listView && canvas.minimapVisible()) {
            limit = Math.min(limit, canvas.minimapLeft() - 3);
        }
        return limit;
    }

    /**
     * Draws the buttons, wrapping before {@code right}.
     *
     * @param scaled whether the labels follow the text scale; false where enlarged labels do not fit
     */
    void render(GuiGraphicsExtractor graphics, int right, boolean scaled) {
        List<Component> labels = labels();
        boolean themes = labels.size() == 7;
        height = ui.buttonHeight(scaled);
        limit = limit(right);
        int[][] boxes = layout(labels, right, scaled);
        int rows = 1;
        for (int[] box : boxes) {
            rows = Math.max(rows, (boxes[0][1] - box[1]) / (height + 3) + 1);
        }
        this.rows = rows;
        this.boxes = boxes;
        int index = 0;

        button(graphics, scaled, boxes[index++], labels.get(0), BookUi.Style.SLATE, !BookSession.listView, canvas::fitToScreen,
                () -> List.of(Component.translatable("questlines.screen.fit_tooltip", BookKeys.FIT.label())));
        renderNextButton(graphics, scaled, boxes[index++], labels.get(1));
        button(graphics, scaled, boxes[index++], labels.get(2), BookUi.Style.SLATE, true, QuestlinesScreens::openHudEditor,
                () -> List.of(Component.translatable("questlines.screen.hud_editor_tooltip")));
        button(graphics, scaled, boxes[index++], labels.get(3), BookUi.Style.SLATE, true, toggleListView,
                () -> List.of(Component.translatable(BookSession.listView ? "questlines.screen.view_graph_tooltip" : "questlines.screen.view_list_tooltip",
                        BookKeys.LIST_VIEW.label())));
        boolean mapOn = QuestlinesClientConfig.BOOK_SHOW_MINIMAP.get();
        button(graphics, scaled, boxes[index++], labels.get(4), mapOn ? BookUi.Style.GOLD : BookUi.Style.SLATE, !BookSession.listView, CanvasToolbar::toggleMinimap,
                () -> List.of(Component.translatable("questlines.screen.minimap_tooltip", BookKeys.MINIMAP.label())));
        if (themes) {
            int[] theme = boxes[index++];
            themeMenu.setButton(theme[0], theme[1], theme[0] + theme[2], theme[1] + height);
            button(graphics, scaled, theme, Component.translatable("questlines.screen.theme"), themeMenu.isOpen() ? BookUi.Style.GOLD : BookUi.Style.SLATE,
                    true, () -> themeMenu.toggle(false),
                    () -> List.of(Component.translatable("questlines.screen.theme_tooltip", BookKeys.THEMES.label()),
                            Component.translatable("questlines.screen.theme_current", themeMenu.current().name()).withStyle(ChatFormatting.GRAY)));
        }
        if (canvas.minimapContains(ui.mouseX, ui.mouseY) && !BookSession.listView) {
            tooltip.accept(List.of(Component.translatable("questlines.screen.minimap"),
                    Component.translatable("questlines.screen.minimap_hint").withStyle(ChatFormatting.GRAY)));
        }
        button(graphics, scaled, boxes[index], labels.getLast(), BookUi.Style.SLATE, true, PartyScreen::open,
                () -> List.of(Component.translatable("questlines.screen.party_tooltip")));
    }

    /** A toolbar button in its box; when hovered it shows the tooltip {@code tip} makes. */
    private void button(GuiGraphicsExtractor graphics, boolean scaled, int[] box, Component label, BookUi.Style style, boolean enabled,
                        Runnable action, Supplier<List<Component>> tip) {
        if (ui.button(scaled, graphics, box[0], box[1], box[2], height, label, style, enabled, action)) {
            tooltip.accept(tip.get());
        }
    }

    /** Next quest, disabled when nothing is left to do; its tooltip names the quest it opens, even while disabled. */
    private void renderNextButton(GuiGraphicsExtractor graphics, boolean scaled, int[] box, Component label) {
        BookNavigation.NextTarget next = nextTarget.get();
        ui.button(scaled, graphics, box[0], box[1], box[2], height, label, BookUi.Style.SLATE, next != null, jumpToNext);
        if (!ui.hovered(box[0], box[1], box[0] + box[2], box[1] + height)) {
            return;
        }
        List<Component> tip = new ArrayList<>();
        tip.add(Component.translatable("questlines.screen.next_quest_tooltip", BookKeys.NEXT_QUEST.label()));
        if (next == null) {
            tip.add(Component.translatable("questlines.screen.next_quest_none").withStyle(ChatFormatting.DARK_GRAY));
        } else if (next.quest().questline().equals(canvas.questline())) {
            tip.add(Component.translatable("questlines.screen.next_quest_target",
                    next.quest().title(), next.index() + 1, next.total()).withStyle(ChatFormatting.GRAY));
        } else {
            QuestView target = next.quest();
            QuestlineView targetLine = ClientQuestData.questline(target.questline());
            Component lineTitle = targetLine != null ? targetLine.title() : Component.literal(target.questline().getPath());
            tip.add(Component.translatable("questlines.screen.next_quest_target_line",
                    target.title(), lineTitle, next.index() + 1, next.total()).withStyle(ChatFormatting.GOLD));
        }
        tooltip.accept(tip);
    }

    /** Forgets the buttons of the last frame, when the toolbar is not shown. */
    void hide() {
        boxes = new int[0][];
    }

    /** Bottom edge for what sits above the toolbar: 3 above its top row, or at the canvas bottom without a toolbar. */
    int top() {
        int bottom = canvas.y1 - 5;
        for (int[] box : boxes) {
            bottom = Math.min(bottom, box[1] - 3);
        }
        return bottom;
    }

    // ------------------------------------------------------------------ last frame, for tests

    int rows() {
        return rows;
    }

    /** The buttons as rectangles {x0, y0, x1, y1}, each {@code buttonHeight} high. */
    List<int[]> rects(int buttonHeight) {
        List<int[]> rects = new ArrayList<>();
        for (int[] box : boxes) {
            rects.add(new int[]{box[0], box[1], box[0] + box[2], box[1] + buttonHeight});
        }
        return rects;
    }

    /**
     * Whether two buttons overlap, or one reaches into the Edit button's corner (or, with enlarged text, past the
     * visible canvas or into the minimap).
     */
    boolean overlap() {
        for (int i = 0; i < boxes.length; i++) {
            int[] a = boxes[i];
            if (a[0] + a[2] > limit) {
                return true;
            }
            for (int j = i + 1; j < boxes.length; j++) {
                int[] b = boxes[j];
                if (a[0] < b[0] + b[2] && b[0] < a[0] + a[2] && a[1] < b[1] + height && b[1] < a[1] + height) {
                    return true;
                }
            }
        }
        return false;
    }
}
