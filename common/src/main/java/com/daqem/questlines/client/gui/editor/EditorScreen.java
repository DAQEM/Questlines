package com.daqem.questlines.client.gui.editor;

import com.daqem.knot.client.viewer.RecipeViewer;
import com.daqem.questlines.client.BookKeys;
import com.daqem.questlines.client.gui.QuestlinesScreens;
import com.daqem.questlines.client.gui.Theme;
import com.daqem.questlines.client.gui.book.BookUi;
import com.daqem.questlines.client.gui.book.QuestCanvas;
import com.daqem.questlines.client.gui.theme.ThemeColor;
import com.daqem.questlines.network.ClientboundEditorPacket;
import com.daqem.questlines.network.ServerboundEditorPacket;
import com.daqem.uilib.gui.LayeredScreen;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * The in-game quest editor: the questline graph of the draft with direct manipulation, a questline sidebar, an
 * inspector generated from the server's type catalog, undo/redo and a problems list. Edits are kept in a server-side
 * draft; players see them only after Publish.
 *
 * <p>The screen holds the draft and the session; its parts ({@link EditorNavigation} for the shown questline and the
 * selection, {@link EditorToolbar}, {@link EditorCanvasInput}, {@link EditorInspector}, {@link EditorActions},
 * {@link DraftSync}, {@link OtherEditors} and others) are collaborators. {@link EditorResponses} reads the server's
 * answers.</p>
 */
public final class EditorScreen extends LayeredScreen {

    private static final int INSPECTOR = 176;

    private static @Nullable EditorScreen current;
    private static boolean allowed;

    private final String token;
    final JsonObject catalog;
    private final JsonObject origins;
    final DraftSync sync = new DraftSync(this);
    final DraftHistory history;
    final BookUi ui = new BookUi();
    final QuestCanvas canvas;
    private final EditorInspector inspector;
    final EditorProblems problems = new EditorProblems(this);
    final OtherEditors others;
    final EditorActions actions = new EditorActions(this);
    private final EditorToolbar toolbar = new EditorToolbar(this, actions);
    private final EditorSidebar sidebar = new EditorSidebar(this, actions);
    private final EditorCanvasInput canvasInput = new EditorCanvasInput(this, actions, new EditorContextMenu(this, actions));
    private final EditorCanvasOverlay overlay = new EditorCanvasOverlay(this, canvasInput);
    private final EditorKeys keys = new EditorKeys(this, actions);

    final EditorNavigation navigation;

    /** The server's number for this open, sent with the close so a stale close cannot end a newer editor. */
    private final int session;
    private List<JsonObject> conflicts;
    /** Templates from the server, or null until requested. */
    private @Nullable List<JsonObject> templates;
    /** Set when the screen is replaced by a fresh one on the same session. */
    private boolean keepSession;
    private boolean refreshPending;
    private @Nullable EditorDialogs.Refreshable dialog;

    private EditorScreen(String token, ClientboundEditorPacket.Opened opened) {
        super(Component.translatable("questlines.editor.title"));
        this.token = token;
        JsonObject data = JsonParser.parseString(opened.draft()).getAsJsonObject();
        this.catalog = data.getAsJsonObject("catalog");
        this.origins = data.has("origins") ? data.getAsJsonObject("origins") : new JsonObject();
        this.history = new DraftHistory(data.getAsJsonObject("files"), this::queueChanges);
        this.others = new OtherEditors(this, opened.you());
        this.session = opened.session();
        this.conflicts = List.copyOf(EditorResponses.objects(data.get("conflicts")));
        this.canvas = new QuestCanvas(Minecraft.getInstance().font);
        this.navigation = new EditorNavigation(this);
        this.inspector = new EditorInspector(this);
    }

    // ------------------------------------------------------------------ session

    /** Whether the server allows this player to open the editor. */
    public static boolean allowed() {
        return allowed;
    }

    static void allow(boolean value) {
        allowed = value;
    }

    /** The open editor screen, or null. */
    public static @Nullable EditorScreen current() {
        return current;
    }

    /** The open editor if it is on screen (directly or behind its bulk generation dialog), or null. */
    static @Nullable EditorScreen shownEditor(Minecraft minecraft) {
        return current != null && current.shown(minecraft) ? current : null;
    }

    /** Opens an editor on a draft session the server started, and asks for its problems. */
    static void open(String token, ClientboundEditorPacket.Opened opened) {
        current = new EditorScreen(token, opened);
        Minecraft.getInstance().gui.setScreen(current);
        current.send(new ServerboundEditorPacket.Validate());
    }

    /** Continues on a fresh draft after another editor discarded the shared one. */
    void replaceWith(String token, ClientboundEditorPacket.Opened opened) {
        canvas.save();
        keepSession = true;
        open(token, opened);
    }

    /** Leaves the editor for the book after the server ended its session. */
    static void close(Minecraft minecraft) {
        if (current != null && current.shown(minecraft)) {
            // The server already ended this session.
            current.keepSession = true;
            current = null;
            QuestlinesScreens.openBook(null);
        }
        current = null;
    }

    boolean hasToken(String token) {
        return this.token.equals(token);
    }

    void send(ServerboundEditorPacket.DraftRequest request) {
        ServerboundEditorPacket.send(token, request);
    }

    // ------------------------------------------------------------------ sync

    /** Rebuilds now, or once the open dialog closes, so remote updates never close a popup under the cursor. */
    void refreshLater() {
        if (hasModal()) {
            refreshPending = true;
        } else {
            rebuildWidgets();
        }
    }

    // ------------------------------------------------------------------ dialogs and server lists

    /** Shows a modal dialog; {@code refreshable} redraws it when server data it shows arrives. */
    void showDialog(EditorDialogs.Panel panel, @Nullable EditorDialogs.Refreshable refreshable) {
        push(panel, LayeredScreen.Mode.MODAL);
        dialog = refreshable;
    }

    /** Documents changed both in the draft and on disk, as the server last sent them. */
    List<JsonObject> conflicts() {
        return conflicts;
    }

    void setConflicts(List<JsonObject> conflicts) {
        this.conflicts = List.copyOf(conflicts);
    }

    /** The quest templates the server last sent, or null until requested. */
    @Nullable List<JsonObject> templates() {
        return templates;
    }

    void setTemplates(List<JsonObject> templates) {
        this.templates = List.copyOf(templates);
    }

    void dialogChanged() {
        if (dialog != null) {
            dialog.refresh();
        }
    }

    private void queueChanges(JsonObject changes) {
        sync.queue(changes);
        navigation.invalidateViews();
    }

    @Override
    public void tick() {
        super.tick();
        sync.tick();
        others.sync();
        if (refreshPending && !hasModal()) {
            refreshPending = false;
            rebuildWidgets();
        }
        if (dialog != null && !hasModal()) {
            dialog = null;
        }
    }

    // ------------------------------------------------------------------ editing

    void setStatus(Component message) {
        toolbar.setStatus(message);
    }

    /** Applies an edit; returns whether anything changed. Structural edits rebuild the inspector. */
    boolean edit(String labelKey, JsonObject changes) {
        return edit(labelKey, null, changes, true);
    }

    boolean edit(String labelKey, @Nullable String mergeKey, JsonObject changes, boolean rebuild) {
        boolean changed = history.edit(labelKey, mergeKey, changes);
        if (changed) {
            navigation.pruneSelection();
            if (rebuild) {
                rebuildWidgets();
            }
        }
        return changed;
    }

    /** Rebuilds the widgets: the inspector follows the selection and the draft. */
    void rebuild() {
        rebuildWidgets();
    }

    /** Rebuilds the widgets, keeping keyboard focus in the inspector search box. */
    void rebuildPreservingFocus() {
        boolean refocus = inspector.searchBox() != null && getFocused() == inspector.searchBox();
        rebuildWidgets();
        var search = inspector.searchBox();
        if (refocus && search != null) {
            setFocused(search);
            search.moveCursorToEnd(false);
        }
    }

    void addInspectorWidget(AbstractWidget widget) {
        addRenderableWidget(widget);
    }

    /** Undoes ({@code forward} false) or redoes one step. */
    void travel(boolean forward) {
        String label = history.travel(forward);
        if (label != null) {
            navigation.pruneSelection();
            setStatus(Component.translatable(forward ? "questlines.editor.redone" : "questlines.editor.undone",
                    Component.translatable(label)));
            rebuildWidgets();
        }
    }

    // ------------------------------------------------------------------ navigation

    /** Selects a document's quest (or questline) and shows a field of it in the inspector. */
    void jumpTo(@Nullable Identifier document, @Nullable String field) {
        if (navigation.jumpTo(document)) {
            inspector.focus(field);
            rebuildWidgets();
        }
    }

    // ------------------------------------------------------------------ packmaker tools

    void openBulkGenerate() {
        sync.flush();
        // The dialog replaces this screen for a moment; the editor session, its locks and presence stay.
        keepSession = true;
        minecraft.gui.setScreen(new BulkGenerateScreen(this));
    }

    /** Whether this editor is on screen, directly or behind its bulk generation dialog. */
    private boolean shown(Minecraft minecraft) {
        return minecraft.gui.screen() == this || minecraft.gui.screen() instanceof BulkGenerateScreen bulk && bulk.editor() == this;
    }

    /** Shows this editor again after a dialog, or the book if the draft was closed meanwhile. */
    void reopen() {
        if (current == this) {
            keepSession = false;
            minecraft.gui.setScreen(this);
        } else {
            QuestlinesScreens.openBook(null);
        }
    }

    // ------------------------------------------------------------------ layout

    /**
     * Right edge of the editor. With JEI or REI installed the editor leaves a strip on the right for the viewer's item
     * list, so items can be dragged from it onto item fields.
     */
    int edge() {
        return width - (RecipeViewer.active().isPresent() ? Math.clamp(width - 480, 0, 150) : 0);
    }

    /** The editor area and the item fields of the inspector, for {@link RecipeViewer#registerGhostTargets}. */
    public static void registerRecipeViewer() {
        RecipeViewer.registerGhostTargets(EditorScreen.class,
                screen -> new Rect2i(0, 0, screen.edge(), screen.height),
                (screen, stack) -> screen.inspector.ghostTargets(stack));
    }

    @Override
    protected void init() {
        int top = EditorToolbar.HEIGHT + 2;
        canvas.setBounds(EditorSidebar.WIDTH + 4, top, edge() - INSPECTOR - 4, height - 4);
        navigation.layoutCanvas();
        inspector.build(edge() - INSPECTOR, top, INSPECTOR - 4, height - EditorToolbar.HEIGHT - 6);
        super.init();
    }

    @Override
    public void removed() {
        super.removed();
        if (!keepSession) {
            // However the screen goes away, other editors stop seeing this one and its locks are released.
            sync.flush();
            send(new ServerboundEditorPacket.Close(session));
        }
    }

    @Override
    public void onClose() {
        sync.flush();
        canvas.save();
        current = null;
        // The draft stays on the server until it is published, discarded or the book reloads.
        QuestlinesScreens.openBook(null);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ------------------------------------------------------------------ rendering

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        int mouseX = graphics.mouseX();
        int mouseY = graphics.mouseY();
        navigation.refreshViews();
        ui.begin(mouseX, mouseY);
        graphics.fill(0, 0, width, height, Theme.color(ThemeColor.EDITOR_BACKGROUND));
        toolbar.render(graphics);
        sidebar.render(graphics);
        boolean mouseOnCanvas = !canvasInput.dragging() && canvas.contains(mouseX, mouseY) && !hasModal();
        boolean moving = canvasInput.moving();
        if (moving) {
            canvasInput.previewMove();
        }
        canvas.render(graphics, mouseOnCanvas, mouseX, mouseY, null);
        overlay.render(graphics, mouseX, mouseY);
        if (moving) {
            navigation.showViews();
        }
        graphics.fill(edge() - INSPECTOR, EditorToolbar.HEIGHT + 2, edge() - 4, height - 4, Theme.color(ThemeColor.EDITOR_PANEL));
        inspector.render(graphics);
        problems.render(graphics);
        ui.end();
        super.extractRenderState(graphics);
    }

    // ------------------------------------------------------------------ input

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (hasModal()) {
            return super.mouseClicked(event, doubleClick);
        }
        if (event.isLeftMouse() && ui.click(event.x(), event.y())) {
            return true;
        }
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }
        if (inspector.contains(event.x(), event.y())) {
            setFocused(null);
            return true;
        }
        if (!canvas.contains(event.x(), event.y())) {
            return false;
        }
        setFocused(null);
        canvasInput.press(event, doubleClick);
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (!canvasInput.dragging() || hasModal()) {
            return super.mouseDragged(event, dx, dy);
        }
        canvasInput.drag(event, dx, dy);
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        return canvasInput.release(event) || super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (!hasModal()) {
            if (inspector.contains(x, y) && inspector.scroll(scrollY)) {
                return true;
            }
            if (problems.scroll(x, y, scrollY) || sidebar.scroll(x, y, scrollY)) {
                return true;
            }
            if (canvas.contains(x, y) && scrollY != 0) {
                canvas.zoom(x, y, scrollY);
                return true;
            }
        }
        return super.mouseScrolled(x, y, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (hasModal() || (getFocused() != null && getFocused().isFocused() && !event.isEscape())) {
            // Publishing works while typing in a field.
            if (BookKeys.EDITOR_PUBLISH.matches(event) && !hasModal()) {
                actions.publish();
                return true;
            }
            return super.keyPressed(event);
        }
        return keys.press(event) || super.keyPressed(event);
    }

    // ------------------------------------------------------------------ queries

    /** The editor state as JSON for tests, see {@link EditorStateReport}. */
    public String describeState() {
        return EditorStateReport.describe(this);
    }

    /** Origin of a document, for the inspector: a pack id or a config file. */
    @Nullable String origin(Identifier id) {
        JsonElement origin = origins.get(id.toString());
        return origin == null ? null : origin.getAsString();
    }
}
