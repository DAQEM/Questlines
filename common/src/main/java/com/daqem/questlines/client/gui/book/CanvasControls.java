package com.daqem.questlines.client.gui.book;

import com.daqem.questlines.client.data.ClientAdminView;
import com.daqem.questlines.client.data.ClientQuestData;
import com.daqem.questlines.client.gui.editor.EditorScreen;
import com.daqem.questlines.client.gui.packmaker.PackmakerClient;
import com.daqem.questlines.client.gui.packmaker.PlaytestLayout;
import com.daqem.questlines.client.gui.packmaker.PlaytestPanel;
import com.daqem.questlines.network.ServerboundEditorPacket;
import com.daqem.questlines.network.view.QuestView;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The controls along the bottom of the canvas and how they share it: the {@link CanvasToolbar} at the left, the Edit
 * button in the right corner, and the playtest controls ({@link PlaytestPanel}) above the toolbar. With enlarged
 * text they may not all fit below the filter chips; then the toolbar, and if needed the playtest bar too, keep labels
 * at the normal size (see {@link #stackLevel}).
 */
final class CanvasControls {

    private final BookUi ui;
    private final QuestCanvas canvas;
    private final CanvasToolbar toolbar;
    private final FilterChipBar chips;
    /** Whether the toolbar and playtest labels followed the text scale in the last frame, for tests. */
    private boolean toolbarScaled = true;
    private boolean playtestScaled = true;
    /** Playtest controls {x0, y0, x1, y1} of the last frame and what they had to keep clear of, for tests. */
    private List<int[]> playtestBoxes = List.of();
    private List<int[]> playtestObstacles = List.of();

    CanvasControls(BookUi ui, QuestCanvas canvas, CanvasToolbar toolbar, FilterChipBar chips) {
        this.ui = ui;
        this.canvas = canvas;
        this.toolbar = toolbar;
        this.chips = chips;
    }

    /** Whether the player may open the editor here: an editor, and not viewing another player's book. */
    private static boolean editable() {
        return EditorScreen.allowed() && !ClientAdminView.active();
    }

    /**
     * Draws the toolbar, the Edit button and the playtest controls.
     *
     * @param panelQuest the quest of the open detail panel, or null when the panel is closed
     */
    void render(GuiGraphicsExtractor graphics, @Nullable QuestView panelQuest) {
        boolean panelVisible = panelQuest != null;
        // The Edit button and the minimap, which the playtest bar keeps clear of.
        boolean editShown = !panelVisible && editable();
        Component editLabel = Component.translatable("questlines.editor.edit");
        int editW = ui.buttonWidth(editLabel);
        int editX = editShown ? canvas.x1 - editW - 5 : -1;
        int editY = canvas.y1 - 5 - ui.buttonHeight();
        List<int[]> obstacles = new ArrayList<>();
        if (editShown) {
            obstacles.add(new int[]{editX, editY, editX + editW, editY + ui.buttonHeight()});
        }
        if (!BookSession.home && !BookSession.listView && canvas.minimapVisible()) {
            obstacles.add(canvas.minimapRect());
        }
        boolean questlineShown = !ClientQuestData.questlines().isEmpty() && !BookSession.home;
        int level = stackLevel(questlineShown, toolbarRight(panelVisible), panelQuest, obstacles);
        toolbarScaled = level < 1;
        playtestScaled = level < 2;
        if (questlineShown) {
            // Buttons under the detail panel must not take clicks meant for the panel.
            ui.clip(canvas.x0, canvas.y0, canvas.visibleX1, canvas.y1);
            toolbar.render(graphics, toolbarRight(panelVisible), toolbarScaled);
            ui.unclip();
        } else {
            toolbar.hide();
        }
        if (editShown) {
            ui.scaledButton(graphics, editX, editY, editW, ui.buttonHeight(), editLabel, BookUi.Style.SLATE, true, ServerboundEditorPacket::open);
        }
        playtestBoxes = List.of();
        playtestObstacles = obstacles;
        if (editable() || PackmakerClient.playtesting()) {
            playtestBoxes = PlaytestPanel.render(ui, graphics, canvas, panelQuest, editX, toolbar.top(), chips.bottom() + 2,
                    obstacles, playtestScaled);
        }
    }

    /**
     * How much of the bottom of the canvas keeps enlarged labels: 0 when the toolbar and the playtest bar both fit
     * below the filter chips at the text scale, 1 when the toolbar has to use normal-size labels to leave room, 2 when
     * the playtest bar has to as well (a narrow canvas, such as with the detail panel open at 2x). Always 0 at 1x.
     */
    private int stackLevel(boolean showToolbar, int right, @Nullable QuestView quest, List<int[]> obstacles) {
        if (!ui.enlarged()) {
            return 0;
        }
        List<Component> labels = showToolbar ? toolbar.labels() : List.of();
        boolean playtest = PackmakerClient.playtesting();
        int top = chips.bottom() + 3;
        for (int level = 0; level < 2; level++) {
            int bottom = canvas.y1 - 5;
            if (showToolbar) {
                for (int[] box : toolbar.layout(labels, right, level < 1)) {
                    bottom = Math.min(bottom, box[1] - 3);
                }
            }
            int stackTop = playtest ? PlaytestPanel.layout(ui, canvas, quest, bottom, top, obstacles, level < 2).barTop() : bottom + 3;
            if (stackTop >= top) {
                return level;
            }
        }
        return 2;
    }

    /** Where the toolbar must stop: before the Edit and Playtest buttons in the bottom right corner when they show. */
    private int toolbarRight(boolean panelVisible) {
        int right = canvas.x1 - 5;
        if (!panelVisible && editable()) {
            right -= ui.buttonWidth(Component.translatable("questlines.editor.edit")) + 3;
            if (!PackmakerClient.playtesting()) {
                right -= ui.buttonWidth(Component.translatable("questlines.playtest.button")) + 2;
            }
        }
        return right;
    }

    // ------------------------------------------------------------------ last frame, for tests

    boolean toolbarScaled() {
        return toolbarScaled;
    }

    boolean playtestScaled() {
        return playtestScaled;
    }

    int playtestControls() {
        return playtestBoxes.size();
    }

    /** The first playtest control as "x0,y0,x1,y1", or "none". */
    String firstPlaytestControl() {
        if (playtestBoxes.isEmpty()) {
            return "none";
        }
        int[] box = playtestBoxes.getFirst();
        return box[0] + "," + box[1] + "," + box[2] + "," + box[3];
    }

    /**
     * Whether a playtest control overlaps another one, a toolbar button, the Edit button, the minimap or a filter
     * chip, or reaches under the detail panel or out of the canvas.
     */
    boolean playtestOverlap() {
        List<int[]> others = new ArrayList<>(playtestObstacles);
        others.addAll(toolbar.rects(ui.buttonHeight()));
        others.addAll(chips.rects());
        for (int i = 0; i < playtestBoxes.size(); i++) {
            int[] a = playtestBoxes.get(i);
            if (a[0] < canvas.x0 || a[1] < canvas.y0 || a[2] > canvas.visibleX1 || a[3] > canvas.y1) {
                return true;
            }
            for (int j = i + 1; j < playtestBoxes.size(); j++) {
                if (PlaytestLayout.intersects(a, playtestBoxes.get(j))) {
                    return true;
                }
            }
            for (int[] other : others) {
                if (PlaytestLayout.intersects(a, other)) {
                    return true;
                }
            }
        }
        return false;
    }
}
