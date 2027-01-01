package com.daqem.questlines.client.gui.book;

import com.daqem.questlines.client.data.ClientQuestData;
import com.daqem.questlines.client.gui.packmaker.PlaytestLayout;
import com.daqem.questlines.client.gui.theme.ThemeSprite;
import com.daqem.questlines.network.view.QuestView;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.function.Consumer;

/**
 * The state filter chips along the top of the canvas, each with the number of matching quests in the questline.
 * Clicking one hides or shows the quests in that state. They follow the text scale; enlarged they wrap into a second
 * row when one does not hold them, and they shrink to badge-only dots when the visible canvas is too narrow.
 */
final class FilterChipBar {

    /** The chips of one frame: their labels and boxes {x, y, width}. */
    private record Chips(QuestFilter.Category[] categories, List<Component> labels, boolean compact, int[][] boxes, int bottom) {
    }

    private final BookUi ui;
    private final QuestCanvas canvas;
    private final Runnable onToggle;
    private final Consumer<List<Component>> tooltip;
    private @Nullable Chips chips;

    /**
     * @param onToggle called after a chip turned its filter on or off
     * @param tooltip  receives the tooltip of the hovered chip
     */
    FilterChipBar(BookUi ui, QuestCanvas canvas, Runnable onToggle, Consumer<List<Component>> tooltip) {
        this.ui = ui;
        this.canvas = canvas;
        this.onToggle = onToggle;
        this.tooltip = tooltip;
    }

    /** Badges of the state chips, matching the node badges of those states. */
    private static ThemeSprite badge(QuestFilter.Category category) {
        return switch (category) {
            case AVAILABLE -> ThemeSprite.BADGE_ALERT;
            case IN_PROGRESS -> ThemeSprite.BADGE_ACTIVE;
            case CLAIMABLE -> ThemeSprite.BADGE_CLAIM;
            case COMPLETED -> ThemeSprite.BADGE_CHECK;
        };
    }

    /** Places the chips for this frame; there are none on the home page or for an empty questline. */
    void layout() {
        if (BookSession.home || canvas.quests().isEmpty()) {
            chips = null;
            return;
        }
        EnumMap<QuestFilter.Category, Integer> counts = new EnumMap<>(QuestFilter.Category.class);
        for (QuestView quest : canvas.quests()) {
            QuestFilter.Category category = QuestFilter.Category.of(quest, ClientQuestData.state(quest.id()), QuestCanvas.progress(quest));
            if (category != null) {
                counts.merge(category, 1, Integer::sum);
            }
        }
        QuestFilter.Category[] categories = QuestFilter.Category.values();
        List<Component> labels = new ArrayList<>();
        int[] widths = new int[categories.length];
        for (int i = 0; i < categories.length; i++) {
            Component label = Component.translatable(categories[i].key).append(" " + counts.getOrDefault(categories[i], 0));
            labels.add(label);
            widths[i] = ui.chipWidth(label);
        }
        int x = canvas.x0 + 5;
        int y = canvas.y0 + 5;
        int height = ui.chipHeight();
        ChipLayout layout = ChipLayout.place(widths, ui.chipWidth(null), 3, canvas.visibleX1 - 5 - x, ui.enlarged(), 2);
        int[][] boxes = new int[categories.length][];
        for (int i = 0; i < categories.length; i++) {
            FlowLayout.Slot slot = layout.slots()[i];
            boxes[i] = new int[]{x + slot.x(), y + slot.row() * (height + 3), slot.width()};
        }
        chips = new Chips(categories, labels, layout.compact(), boxes, y + layout.rows() * height + (layout.rows() - 1) * 3);
    }

    void render(GuiGraphicsExtractor graphics) {
        Chips chips = this.chips;
        if (chips == null) {
            return;
        }
        for (int i = 0; i < chips.categories().length; i++) {
            QuestFilter.Category category = chips.categories()[i];
            Component label = chips.compact() ? null : chips.labels().get(i);
            int[] box = chips.boxes()[i];
            boolean on = BookSession.FILTERS.contains(category);
            Component narration = Component.translatable(on ? "questlines.narration.filter_on" : "questlines.narration.filter_off", chips.labels().get(i));
            boolean hovered = ui.chip(graphics, box[0], box[1], box[2], label, narration, badge(category), on, () -> {
                if (!BookSession.FILTERS.remove(category)) {
                    BookSession.FILTERS.add(category);
                }
                onToggle.run();
            });
            if (hovered) {
                tooltip.accept(List.of(chips.labels().get(i), Component.translatable(on ? "questlines.screen.filter.hide" : "questlines.screen.filter.show")
                        .withStyle(ChatFormatting.GRAY)));
            }
        }
    }

    /** Bottom edge of the chips: 18 below the canvas top at the normal text size, or 5 without chips. */
    int bottom() {
        return chips != null ? chips.bottom() : canvas.y0 + 5;
    }

    // ------------------------------------------------------------------ last frame, for tests

    int rows() {
        Chips chips = this.chips;
        return chips == null ? 0 : (chips.bottom() - canvas.y0 - 5 + 3) / (ui.chipHeight() + 3);
    }

    boolean compact() {
        return chips != null && chips.compact();
    }

    /** The chips as rectangles {x0, y0, x1, y1}. */
    List<int[]> rects() {
        List<int[]> rects = new ArrayList<>();
        if (chips != null) {
            for (int[] box : chips.boxes()) {
                rects.add(new int[]{box[0], box[1], box[0] + box[2], box[1] + ui.chipHeight()});
            }
        }
        return rects;
    }

    /** Whether two chips overlap, or one reaches under the detail panel. */
    boolean overlap() {
        List<int[]> rects = rects();
        for (int i = 0; i < rects.size(); i++) {
            int[] a = rects.get(i);
            if (a[2] > canvas.visibleX1 - 5) {
                return true;
            }
            for (int j = i + 1; j < rects.size(); j++) {
                if (PlaytestLayout.intersects(a, rects.get(j))) {
                    return true;
                }
            }
        }
        return false;
    }
}
