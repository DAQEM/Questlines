package com.daqem.questlines.client.gui.book;

import com.daqem.knot.client.viewer.RecipeViewer;
import com.daqem.questlines.client.config.QuestlinesClientConfig;
import com.daqem.questlines.client.data.ClientAdminView;
import com.daqem.questlines.client.data.ClientQuestData;
import com.daqem.questlines.client.data.SeenTracker;
import com.daqem.questlines.client.gui.GuiUtil;
import com.daqem.questlines.client.gui.QuestlineCompleteCard;
import com.daqem.questlines.client.gui.Theme;
import com.daqem.questlines.client.gui.theme.ThemeColor;
import com.daqem.questlines.client.gui.theme.ThemeDefinition;
import com.daqem.questlines.client.gui.theme.ThemeManager;
import com.daqem.questlines.client.gui.theme.ThemeSprite;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.uilib.gui.AbstractScreen;
import com.daqem.uilib.gui.background.BlurredBackground;
import com.daqem.uilib.gui.background.CombinedBackground;
import com.daqem.uilib.gui.background.DarkenedBackground;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * The quest book: questlines in a sidebar, the selected questline as a pannable graph, and a detail panel for the
 * selected quest. The screen puts its parts together and routes input to them: the {@link BookHeader}, the
 * {@link BookSidebar} with its {@link BookSearch}, the home page, list view or graph, the {@link FilterChipBar}, the
 * {@link CanvasControls} with the {@link CanvasToolbar}, the {@link ThemeMenu} and the sliding detail panel. What is
 * selected lives in the {@link BookSelection}; presses on the canvas go to the {@link CanvasMouse} and keys to the
 * {@link BookKeyboard}.
 */
public class QuestBookScreen extends AbstractScreen {

    static final ItemStack FALLBACK_ICON = new ItemStack(Items.WRITABLE_BOOK);
    /** The list view starts below the filter chips: 21 below the canvas top at the normal text size. */
    private static final int LIST_TOP = 21;

    private final BookUi ui = new BookUi();
    private final BookFrame frame = new BookFrame();
    private final QuestCanvas canvas;
    private final BookSelection selection;
    private final QuestDetailPanel panel;
    private final PanelSlide slide;
    private final QuestListView list = new QuestListView(ui);
    private final HomeView home = new HomeView(ui);
    private final BookHeader header;
    private final BookSidebar sidebar;
    private final BookSearch search;
    private final FilterChipBar chips;
    private final ThemeMenu themeMenu;
    private final CanvasControls controls;
    private final BookKeyboard keyboard;
    private final CanvasMouse mouse;
    private final BookStateReport report;
    private final Runnable listener;

    private @Nullable Identifier pendingFocus;
    private @Nullable List<Component> headerTooltip;
    /** Last text sent to the narrator, also reported to tests. */
    private String lastNarration = "";

    public QuestBookScreen(@Nullable Identifier focus) {
        super(Component.translatable("questlines.screen.title"));
        setBackground(new CombinedBackground(new BlurredBackground(), new DarkenedBackground()));
        this.canvas = new QuestCanvas(this.font);
        this.canvas.setNewMarker(NewMarkers::isNew);
        this.selection = new BookSelection(canvas, frame, this::closePanelAtOnce);
        this.listener = selection::onDataChanged;
        this.panel = new QuestDetailPanel(ui, selection::openQuest, selection::selectQuestline, selection::deselect,
                new QuestDetailPanel.History(selection::canGoBack, selection::canGoForward, selection::goBack, selection::goForward));
        this.slide = new PanelSlide(canvas, panel, frame);
        this.header = new BookHeader(ui, frame, this::onClose);
        this.sidebar = new BookSidebar(ui, frame, canvas, this::setFocused, selection::showHome, selection::openQuestline,
                questId -> selection.focus(questId, true), this::showTooltip);
        this.search = sidebar.search;
        this.chips = new FilterChipBar(ui, canvas, list::resetScroll, this::showTooltip);
        this.themeMenu = new ThemeMenu(ui, canvas, selection::currentQuestline, this::narrate);
        CanvasToolbar toolbar = new CanvasToolbar(ui, canvas, themeMenu, selection::nextTarget, selection::jumpToNext,
                this::toggleListView, this::showTooltip);
        this.controls = new CanvasControls(ui, canvas, toolbar, chips);
        this.keyboard = new BookKeyboard(ui, canvas, list, selection, search, themeMenu, this::narrate, this::toggleListView,
                this::showRecipes, this::onClose);
        this.mouse = new CanvasMouse(canvas);
        this.report = new BookStateReport(ui, canvas, selection, search, chips, toolbar, controls, themeMenu, keyboard);
        this.pendingFocus = focus;
    }

    /** Makes the book open at this questline next time, for example from a Quest Board. */
    public static void rememberQuestline(Identifier questline) {
        BookSession.questline = questline;
    }

    /** Forgets the remembered questline and view positions, for example after leaving a server. */
    public static void resetSession() {
        BookSession.reset();
    }

    @Override
    public void added() {
        ClientQuestData.addListener(listener);
    }

    @Override
    public void removed() {
        setFocused(null);
        // Closing the book ends an admin view; the server then sends the local player's own book again.
        ClientAdminView.close();
        ClientQuestData.removeListener(listener);
        canvas.save();
        sidebar.saveScroll();
        SeenTracker.commitAndSave();
    }

    /**
     * A compact JSON summary of what the book shows, for automated in-game tests and debugging: the open questline,
     * view mode, filters, selection, minimap and which quests carry a "new" dot.
     */
    public String describeState() {
        return report.describe(width, height, listTop(), lastNarration, slide.shown());
    }

    /** Selects a quest, switching to its questline and moving the view to it. */
    public void focus(Identifier questId) {
        selection.focus(questId, true);
    }

    // ------------------------------------------------------------------ layout

    @Override
    protected void init() {
        boolean firstInit = canvas.questline() == null;
        if (firstInit) {
            frame.applyTheme(ThemeManager.forQuestline(BookSelection.openingQuestline(pendingFocus)));
        }
        layout();
        if (firstInit) {
            selection.open(pendingFocus);
            pendingFocus = null;
        }
        slide.updateBounds();
        boolean wasSearchFocused = search.isFocused();
        addWidget(search.createBox());
        search.place();
        if (wasSearchFocused) {
            search.focus();
        }
        super.init();
    }

    /** Places the frame, sidebar, canvas and search field for the window size and the theme's frame metrics. */
    private void layout() {
        frame.place(width, height, canvas);
        search.place();
    }

    /** Switches the frame layout and search box colors when the theme changed (another questline, or the picker). */
    private void followTheme(ThemeDefinition theme) {
        if (frame.madeFor(theme)) {
            return;
        }
        if (frame.applyTheme(theme)) {
            layout();
            slide.updateBounds();
        }
        search.style();
    }

    /** Another questline opened: the detail panel closes without sliding. */
    private void closePanelAtOnce() {
        slide.reset();
    }

    /** Where the list view starts, below the filter chips: {@link #LIST_TOP} below the canvas top at the normal text size. */
    private int listTop() {
        return Math.max(LIST_TOP, chips.bottom() - canvas.y0 + 3);
    }

    /** The "What's next" sections of the home page. */
    static List<WhatsNext.Section> homeSections() {
        return WhatsNext.build(ClientQuestData.questlines(), ClientQuestData.categories(), ClientQuestData::questsIn,
                ClientQuestData::state, QuestCanvas::progress,
                ClientQuestData.recentProgressed().stream().map(QuestView::id).toList(), NewMarkers::isNew);
    }

    /** The sections of the list view for the questline on the canvas. */
    static List<QuestListView.Section> listSections(QuestCanvas canvas, QuestFilter filter) {
        return QuestListView.sections(canvas.quests(), ClientQuestData::state, QuestCanvas::progress, filter);
    }

    private void toggleListView() {
        BookSession.listView = !BookSession.listView;
        list.resetScroll();
        Identifier selected = selection.selected();
        if (!BookSession.listView && selected != null) {
            QuestView quest = ClientQuestData.quest(selected);
            if (quest != null) {
                canvas.ensureVisible(quest);
            }
        }
    }

    private void showTooltip(List<Component> tooltip) {
        headerTooltip = tooltip;
    }

    /** Reads text with the vanilla narrator (when it is on) and remembers it for tests. */
    private void narrate(Component text) {
        lastNarration = text.getString();
        if (minecraft != null) {
            minecraft.getNarrator().saySystemNow(text);
        }
    }

    /** Opens JEI or REI (through Knot) for the objective or reward item under the cursor, if a viewer is installed. */
    private boolean showRecipes() {
        ItemStack stack = slide.shown() ? panel.hoveredStack : null;
        return stack != null && !stack.isEmpty() && RecipeViewer.openRecipes(stack.copy());
    }

    // ------------------------------------------------------------------ rendering

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        ThemeDefinition theme = themeMenu.current();
        followTheme(theme);
        ThemeDefinition previous = Theme.enter(theme);
        try {
            renderBook(graphics);
        } finally {
            Theme.restore(previous);
        }
    }

    private void renderBook(GuiGraphicsExtractor graphics) {
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        ui.begin(mouseX, mouseY);
        slide.animate(selection.selected());

        graphics.blitSprite(GuiPipeline.TEXTURED, Theme.sprite(ThemeSprite.FRAME), frame.left, frame.top,
                frame.right - frame.left, frame.bottom - frame.top);
        headerTooltip = header.render(graphics, this.title, selection.currentQuestline());
        sidebar.render(graphics, selection.selected());
        super.extractRenderState(graphics);

        QuestView panelView = slide.visibleQuest(selection.selected());
        boolean panelVisible = panelView != null;
        if (ClientQuestData.questlines().isEmpty()) {
            renderEmpty(graphics, Component.translatable("questlines.screen.empty"));
        } else {
            renderContent(graphics, mouseX, mouseY, panelVisible);
        }
        controls.render(graphics, panelView);
        if (panelVisible) {
            panel.render(graphics, panelView);
        }
        if (themeMenu.isOpen()) {
            themeMenu.render(graphics);
        }
        ui.end();
        if (QuestlineCompleteCard.current() != null) {
            QuestlineCompleteCard.render(graphics, font, true);
        } else {
            renderTooltips(graphics, mouseX, mouseY, panelVisible);
        }
    }

    /** The home page, the list view or the graph, with the filter chips above the latter two. */
    private void renderContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean panelVisible) {
        boolean mouseOnCanvas = !mouse.panning() && !(panelVisible && panel.contains(mouseX, mouseY));
        QuestFilter filter = search.filter();
        canvas.setFilter(filter);
        chips.layout();
        if (BookSession.home) {
            home.render(graphics, canvas.x0, canvas.y0, canvas.x1, canvas.y1, homeSections(),
                    WhatsNext.summary(ClientQuestData.allQuests(), ClientQuestData::state), quest -> focus(quest.id()));
            NewMarkers.viewed(home.onScreen);
            NewMarkers.markSeen(home.hovered);
        } else if (BookSession.listView) {
            graphics.blitSprite(GuiPipeline.TEXTURED, Theme.sprite(ThemeSprite.PAPER), canvas.x0, canvas.y0, canvas.x1 - canvas.x0, canvas.y1 - canvas.y0);
            list.keyboardFocus = keyboard.quest;
            list.render(graphics, canvas.x0, canvas.y0 + listTop(), canvas.visibleX1, canvas.y1, listSections(canvas, filter), selection.selected(),
                    ClientQuestData::state, QuestCanvas::progress, NewMarkers::isNew, quest -> selection.openQuest(quest.id()));
            NewMarkers.viewed(list.onScreen);
            NewMarkers.markSeen(list.hovered);
        } else {
            renderGraph(graphics, mouseOnCanvas, mouseX, mouseY);
        }
        if (!BookSession.home) {
            chips.render(graphics);
        }
        if (!BookSession.home && canvas.quests().isEmpty()) {
            graphics.centeredText(font, Component.translatable("questlines.screen.empty_questline"), (canvas.x0 + canvas.x1) / 2,
                    (canvas.y0 + canvas.y1) / 2 - 4, Theme.color(ThemeColor.TEXT_MUTED));
        }
        if (!BookSession.listView && !BookSession.home && canvas.hovered() != null) {
            graphics.requestCursor(CursorTypes.POINTING_HAND);
        } else if (mouse.panning()) {
            graphics.requestCursor(CursorTypes.RESIZE_ALL);
        }
    }

    private void renderGraph(GuiGraphicsExtractor graphics, boolean mouseOnCanvas, int mouseX, int mouseY) {
        canvas.showMinimap = QuestlinesClientConfig.BOOK_SHOW_MINIMAP.get();
        // Above the Edit and Playtest buttons, which grow with the text: 24 at 1x as always.
        canvas.minimapBottomInset = Math.max(24, ui.buttonHeight() + 9);
        canvas.background = ThemeManager.background(canvas.questline()).orElse(null);
        canvas.keyboardFocus = keyboard.quest;
        canvas.render(graphics, mouseOnCanvas, mouseX, mouseY, selection.selected());
        NewMarkers.viewed(canvas.onScreen);
        NewMarkers.markSeen(canvas.hovered());
    }

    /** The small "new" marker used in the sidebar, on canvas nodes and in the list view. */
    static void newDot(GuiGraphicsExtractor graphics, int x, int y) {
        graphics.fill(x + 1, y, x + 5, y + 6, Theme.color(ThemeColor.OUTLINE));
        graphics.fill(x, y + 1, x + 6, y + 5, Theme.color(ThemeColor.OUTLINE));
        graphics.fill(x + 1, y + 1, x + 5, y + 5, Theme.color(ThemeColor.NEW_DOT));
        graphics.fill(x + 1, y + 1, x + 3, y + 2, Theme.color(ThemeColor.NEW_DOT_HIGHLIGHT));
    }

    private void renderEmpty(GuiGraphicsExtractor graphics, Component text) {
        graphics.blitSprite(GuiPipeline.TEXTURED, Theme.sprite(ThemeSprite.PAPER), canvas.x0, canvas.y0, canvas.x1 - canvas.x0, canvas.y1 - canvas.y0);
        int cx = (canvas.x0 + canvas.x1) / 2;
        int cy = (canvas.y0 + canvas.y1) / 2;
        GuiUtil.item(graphics, FALLBACK_ICON, cx, cy - 14, 2.0F);
        graphics.centeredText(font, text, cx, cy + 6, Theme.color(ThemeColor.TEXT_MUTED));
    }

    /**
     * One tooltip, in order of precedence: a hovered button, an item or text in the detail panel, a hovered quest, the
     * quest the arrow keys moved to, or a questline's description in the sidebar.
     */
    private void renderTooltips(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean panelVisible) {
        if (headerTooltip != null) {
            graphics.setComponentTooltipForNextFrame(font, headerTooltip, mouseX, mouseY);
            return;
        }
        if (panelVisible && panel.hoveredStack != null) {
            ItemStack stack = panel.hoveredStack;
            List<Component> lines = new ArrayList<>(Screen.getTooltipFromItem(minecraft, stack));
            lines.addAll(QuestTooltips.itemHints(panel.hoveredCycleSize, RecipeViewer.active().isPresent()));
            graphics.setTooltipForNextFrame(font, lines, stack.getTooltipImage(), mouseX, mouseY, stack.get(DataComponents.TOOLTIP_STYLE));
            return;
        }
        if (panelVisible && panel.hoveredTooltip != null) {
            graphics.setTooltipForNextFrame(font, panel.hoveredTooltip, mouseX, mouseY);
            return;
        }
        QuestView hovered = BookSession.home ? home.hovered : BookSession.listView ? list.hovered : canvas.hovered();
        if (hovered != null) {
            graphics.setComponentTooltipForNextFrame(font, QuestTooltips.quest(hovered), mouseX, mouseY);
            return;
        }
        QuestView keyed = keyboard.quest == null || BookSession.home || BookSession.listView || selection.selected() != null
                ? null : ClientQuestData.quest(keyboard.quest);
        if (keyed != null && keyed.questline().equals(canvas.questline())) {
            int half = Math.round(QuestCanvas.nodeSize(keyed) * canvas.zoom() / 2);
            graphics.setComponentTooltipForNextFrame(font, QuestTooltips.quest(keyed),
                    (int) canvas.screenX(keyed.x() * QuestCanvas.GRID) + half, (int) canvas.screenY(keyed.y() * QuestCanvas.GRID) + half);
            return;
        }
        List<Component> description = sidebar.tooltip(mouseX, mouseY);
        if (description != null) {
            graphics.setComponentTooltipForNextFrame(font, description, mouseX, mouseY);
        }
    }

    // ------------------------------------------------------------------ input

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        boolean insideSearch = search.contains(event.x(), event.y());
        if (!insideSearch) {
            search.unfocus();
        }
        if (QuestlineCompleteCard.current() != null) {
            QuestlineCompleteCard.dismiss();
            return true;
        }
        ui.clearFocus();
        keyboard.quest = null;
        boolean menuWasOpen = themeMenu.beforeClick();
        if (event.isLeftMouse() && ui.click(event.x(), event.y())) {
            themeMenu.afterControlClick(menuWasOpen, event.x(), event.y());
            return true;
        }
        if (themeMenu.close()) {
            return true;
        }
        if (event.isLeftMouse() && showRecipes()) {
            return true;
        }
        if (insideSearch) {
            if (super.mouseClicked(event, doubleClick)) {
                return true;
            }
            if (event.isLeftMouse()) {
                search.focus();
                return true;
            }
        }
        boolean overPanel = slide.shown() && panel.contains(event.x(), event.y());
        return mouse.press(event, overPanel, quest -> {
            pick(quest);
            canvas.centerOn(quest);
        }) || super.mouseClicked(event, doubleClick);
    }

    /** A click on a quest node: selects it with the click sound. */
    private void pick(QuestView quest) {
        ui.playClick();
        selection.select(quest.id(), true);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        return mouse.drag(event.x(), event.y(), dx, dy) || super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        boolean handled = mouse.release(event, quest -> {
            pick(quest);
            canvas.ensureVisible(quest);
        }, selection::deselect);
        return handled || super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (selection.selected() != null && panel.contains(x, y)) {
            panel.scroll(scrollY);
            return true;
        }
        if (GuiUtil.inside(x, y, frame.sideX0, frame.sideY0, frame.sideX1, frame.sideY1)) {
            sidebar.scroll(scrollY);
            return true;
        }
        if (BookSession.home && canvas.contains(x, y)) {
            home.scroll(scrollY, canvas.y1 - canvas.y0 - 25);
            return true;
        }
        if (BookSession.listView && canvas.contains(x, y)) {
            list.scroll(scrollY, canvas.y1 - canvas.y0 - listTop() - 22);
            return true;
        }
        if (canvas.contains(x, y) && scrollY != 0 && !canvas.minimapContains(x, y)) {
            canvas.zoom(x, y, scrollY);
            return true;
        }
        return super.mouseScrolled(x, y, scrollX, scrollY);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (!keyboard.acceptsText()) {
            return false;
        }
        return super.charTyped(event);
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        keyboard.keyReleased();
        return super.keyReleased(event);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        return keyboard.keyPressed(event) || super.keyPressed(event);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
