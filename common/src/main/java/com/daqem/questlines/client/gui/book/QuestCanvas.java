package com.daqem.questlines.client.gui.book;

import com.daqem.questlines.book.Appearance;
import com.daqem.questlines.book.Requirement;
import com.daqem.questlines.client.data.ClientQuestData;
import com.daqem.questlines.client.gui.GuiUtil;
import com.daqem.questlines.client.gui.Theme;
import com.daqem.questlines.client.gui.theme.ThemeSprite;
import com.daqem.questlines.network.view.ObjectiveView;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.network.view.QuestlineView;
import com.daqem.questlines.network.view.RequirementView;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * The pannable, zoomable graph of one questline. Quest positions are in grid units; {@link #GRID} pixels per unit at
 * zoom 1.
 */
public final class QuestCanvas {

    public static final int GRID = 32;
    static final int NODE = 24;
    private static final float[] ZOOMS = {0.5F, 0.75F, 1.0F, 1.25F, 1.5F, 2.0F};
    private static final float MARGIN = GRID * 1.5F;

    private final QuestNodeRenderer nodes;
    private final MinimapRenderer minimapRenderer;
    public int x0;
    public int y0;
    public int x1;
    public int y1;
    /** Right edge of the part of the canvas not covered by the detail panel, used when centering. */
    public int visibleX1;

    private @Nullable Identifier questline;
    private QuestGraph graph = QuestGraph.EMPTY;

    private double camX;
    private double camY;
    private float zoom = 1.0F;
    private @Nullable QuestView hovered;

    public QuestCanvas(Font font) {
        this.nodes = new QuestNodeRenderer(font);
        this.minimapRenderer = new MinimapRenderer(this, font);
    }

    public void setBounds(int x0, int y0, int x1, int y1) {
        this.x0 = x0;
        this.y0 = y0;
        this.x1 = x1;
        this.y1 = y1;
        this.visibleX1 = x1;
    }

    public @Nullable Identifier questline() {
        return questline;
    }

    List<QuestView> quests() {
        return graph.quests();
    }

    QuestGraph graph() {
        return graph;
    }

    public @Nullable QuestView hovered() {
        return hovered;
    }

    /** Shows a questline, restoring the camera from this session or centering on its quests. */
    void load(Identifier questline) {
        if (this.questline != null) {
            save();
        }
        this.questline = questline;
        refresh();
        BookSession.Camera camera = BookSession.camera(questline);
        if (camera != null) {
            restoreCamera(camera);
            clampCamera();
        } else {
            zoom = 1.0F;
            QuestlineView view = ClientQuestData.questline(questline);
            QuestView focus = view != null && view.focus().isPresent() ? graph.quest(view.focus().get()) : null;
            if (focus != null) {
                centerOn(focus);
            } else {
                center();
            }
        }
    }

    /** Re-reads the quests of the current questline after the client data changed. */
    void refresh() {
        hovered = null;
        graph = questline == null ? QuestGraph.EMPTY : QuestGraph.of(ClientQuestData.questsIn(questline));
    }

    /** Editor selection; when set, nodes are drawn without player state and selected nodes are outlined. */
    private @Nullable Set<Identifier> selection;

    /** Shows draft quests instead of the player's book. Call {@link #editing} first to bind the camera. */
    public void preview(List<QuestView> views, Set<Identifier> selection) {
        this.selection = selection;
        graph = QuestGraph.of(views);
    }

    /** Binds the canvas to a questline being edited, restoring its saved camera, without reading client data. */
    public void editing(Identifier questline) {
        if (questline.equals(this.questline)) {
            return;
        }
        if (this.questline != null) {
            save();
        }
        this.questline = questline;
        BookSession.Camera camera = BookSession.camera(questline);
        if (camera != null) {
            restoreCamera(camera);
        }
    }

    private void restoreCamera(BookSession.Camera camera) {
        camX = camera.x();
        camY = camera.y();
        zoom = camera.zoom();
    }

    public float zoom() {
        return zoom;
    }

    public void save() {
        if (questline != null) {
            BookSession.saveCamera(questline, camX, camY, zoom);
        }
    }

    void center() {
        camX = (graph.minX() + graph.maxX()) / 2.0;
        camY = (graph.minY() + graph.maxY()) / 2.0;
        // Keep the graph centered in the uncovered part when the detail panel is open.
        camX += (x1 - visibleX1) / 2.0 / zoom;
        clampCamera();
    }

    public void centerOn(QuestView quest) {
        camX = quest.x() * GRID + (x1 - visibleX1) / 2.0 / zoom;
        camY = quest.y() * GRID;
        clampCamera();
    }

    /** Adjusts zoom and camera so every quest in the current questline fits inside the visible canvas area. */
    public void fitToScreen() {
        if (graph.quests().isEmpty()) {
            zoom = 1.0F;
            center();
            return;
        }
        double availW = Math.max(40, (visibleX1 - x0) - NODE * 2.0);
        double availH = Math.max(40, (y1 - y0) - NODE * 2.0);
        double spanW = Math.max(NODE, (graph.maxX() - graph.minX()) + NODE * 1.5);
        double spanH = Math.max(NODE, (graph.maxY() - graph.minY()) + NODE * 1.5);
        double targetZoom = Math.min(availW / spanW, availH / spanH);
        float chosen = ZOOMS[0];
        for (float z : ZOOMS) {
            if (z <= targetZoom + 0.02) {
                chosen = z;
            }
        }
        zoom = chosen;
        center();
    }

    /** Makes sure a quest is not hidden under the detail panel or outside the view. */
    void ensureVisible(QuestView quest) {
        double sx = screenX(quest.x() * GRID);
        double sy = screenY(quest.y() * GRID);
        int pad = (int) (NODE * zoom);
        if (sx < x0 + pad || sx > visibleX1 - pad || sy < y0 + pad || sy > y1 - pad) {
            centerOn(quest);
        }
    }

    public void pan(double dx, double dy) {
        camX -= dx / zoom;
        camY -= dy / zoom;
        clampCamera();
    }

    public void zoom(double mouseX, double mouseY, double direction) {
        int index = 0;
        for (int i = 0; i < ZOOMS.length; i++) {
            if (Math.abs(ZOOMS[i] - zoom) < 0.01F) {
                index = i;
            }
        }
        int next = Math.clamp(index + (direction > 0 ? 1 : -1), 0, ZOOMS.length - 1);
        if (next == index) {
            return;
        }
        double anchorX = canvasX(mouseX);
        double anchorY = canvasY(mouseY);
        zoom = ZOOMS[next];
        camX = anchorX - (mouseX - centerX()) / zoom;
        camY = anchorY - (mouseY - centerY()) / zoom;
        clampCamera();
    }

    /** Lets the view pan until the outermost quests reach the edge of the canvas, but not further. */
    private void clampCamera() {
        double marginX = Math.max(MARGIN, (x1 - x0) / 2.0 / zoom - NODE);
        double marginY = Math.max(MARGIN, (y1 - y0) / 2.0 / zoom - NODE);
        camX = Math.clamp(camX, graph.minX() - marginX, graph.maxX() + marginX);
        camY = Math.clamp(camY, graph.minY() - marginY, graph.maxY() + marginY);
    }

    private double centerX() {
        return (x0 + x1) / 2.0;
    }

    private double centerY() {
        return (y0 + y1) / 2.0;
    }

    public double canvasX(double screenX) {
        return camX + (screenX - centerX()) / zoom;
    }

    public double canvasY(double screenY) {
        return camY + (screenY - centerY()) / zoom;
    }

    public double screenX(double canvasX) {
        return centerX() + (canvasX - camX) * zoom;
    }

    public double screenY(double canvasY) {
        return centerY() + (canvasY - camY) * zoom;
    }

    public boolean contains(double x, double y) {
        return GuiUtil.inside(x, y, x0, y0, x1, y1);
    }

    public static int nodeSize(QuestView quest) {
        return Math.round(NODE * Math.max(0.5F, quest.size()) * Theme.shapeScale(quest.shape()));
    }

    public @Nullable QuestView questAt(double mouseX, double mouseY) {
        return contains(mouseX, mouseY) ? graph.questAt(canvasX(mouseX), canvasY(mouseY)) : null;
    }

    /** The quests as points for keyboard navigation, at their map positions. */
    List<GraphNavigation.Node> navigationNodes() {
        return graph.navigationNodes();
    }

    /** Quests joined by a dependency line, in both directions. */
    Map<Identifier, Set<Identifier>> links() {
        return graph.links();
    }

    /** Map position at the middle of the part of the canvas the detail panel leaves uncovered. */
    double viewCenterX() {
        return canvasX((x0 + visibleX1) / 2.0);
    }

    double viewCenterY() {
        return canvasY((y0 + y1) / 2.0);
    }

    /** Quest the keyboard focus is on (arrow keys), drawn with corner brackets; null when none. */
    @Nullable Identifier keyboardFocus;

    /** Quests that match the filter are drawn normally; the rest are dimmed. */
    private QuestFilter filter = QuestFilter.NONE;
    /** Quests the player has not looked at yet get a small dot. */
    private Predicate<Identifier> isNew = id -> false;

    void setFilter(QuestFilter filter) {
        this.filter = filter;
    }

    void setNewMarker(Predicate<Identifier> isNew) {
        this.isNew = isNew;
    }

    boolean matchesFilter(QuestView quest) {
        return !filter.active() || filter.matches(quest, ClientQuestData.state(quest.id()), progress(quest));
    }

    /** Quests drawn inside the uncovered part of the canvas this frame, used to mark them as seen. */
    final List<Identifier> onScreen = new ArrayList<>();

    public void render(GuiGraphicsExtractor graphics, boolean mouseAllowed, int mouseX, int mouseY, @Nullable Identifier selected) {
        graphics.blitSprite(GuiPipeline.TEXTURED, Theme.sprite(ThemeSprite.PAPER), x0, y0, x1 - x0, y1 - y0);
        graphics.enableScissor(x0 + 2, y0 + 2, x1 - 2, y1 - 2);
        CanvasBackdrop.render(graphics, this, background);

        hovered = mouseAllowed && !minimapContains(mouseX, mouseY) ? questAt(mouseX, mouseY) : null;
        Identifier focus = hovered != null ? hovered.id() : selected;
        @Nullable Set<Identifier> matching = selection == null && filter.active() ? filterMatches() : null;

        graphics.pose().pushMatrix();
        graphics.pose().translate((float) (centerX() - camX * zoom), (float) (centerY() - camY * zoom));
        graphics.pose().scale(zoom, zoom);
        renderEdges(graphics, focus, matching);
        renderNodes(graphics, selected, matching);
        graphics.pose().popMatrix();

        minimap = selection == null && showMinimap && !graph.quests().isEmpty() && !fitsOnScreen() ? minimapLayout() : null;
        if (minimap != null) {
            minimapRenderer.render(graphics, minimap, matching, selected, minimapContains(mouseX, mouseY));
        }
        graphics.disableScissor();
    }

    private Set<Identifier> filterMatches() {
        Set<Identifier> matching = new HashSet<>();
        for (QuestView quest : graph.quests()) {
            if (matchesFilter(quest)) {
                matching.add(quest.id());
            }
        }
        return matching;
    }

    /**
     * Draws the dependency arrows: plain ones first, then the ones touching the focused quest on top. With a filter
     * ({@code matching} not null) arrows not between two matching quests are faded.
     */
    private void renderEdges(GuiGraphicsExtractor graphics, @Nullable Identifier focus, @Nullable Set<Identifier> matching) {
        for (int pass = 0; pass < 2; pass++) {
            for (QuestView quest : graph.quests()) {
                for (RequirementView req : quest.requires()) {
                    QuestView required = req.kind() == Requirement.Kind.QUESTLINE ? null : graph.quest(req.target());
                    boolean highlighted = focus != null && (focus.equals(quest.id()) || focus.equals(req.target()));
                    if (required == null || highlighted != (pass == 1)) {
                        continue;
                    }
                    boolean faded = matching != null && !(matching.contains(quest.id()) && matching.contains(required.id()));
                    nodes.renderEdge(graphics, required, quest, req.met(), highlighted, faded);
                }
            }
        }
    }

    /** Draws the quests in view and records which of them the detail panel leaves uncovered in {@link #onScreen}. */
    private void renderNodes(GuiGraphicsExtractor graphics, @Nullable Identifier selected, @Nullable Set<Identifier> matching) {
        long time = Util.getMillis();
        onScreen.clear();
        for (QuestView quest : graph.quests()) {
            if (isVisible(quest)) {
                nodes.renderNode(graphics, quest, time, look(quest, selected, matching));
                if (selection == null && isUncovered(quest)) {
                    onScreen.add(quest.id());
                }
            }
        }
    }

    private QuestNodeRenderer.Look look(QuestView quest, @Nullable Identifier selected, @Nullable Set<Identifier> matching) {
        boolean playerView = selection == null;
        boolean match = matching == null || matching.contains(quest.id());
        QuestNodeRenderer.FilterMark mark = !match ? QuestNodeRenderer.FilterMark.DIMMED
                : matching != null && filter.hasQuery() ? QuestNodeRenderer.FilterMark.MATCHED
                : QuestNodeRenderer.FilterMark.NONE;
        boolean isSelected = selection == null ? quest.id().equals(selected) : selection.contains(quest.id());
        return new QuestNodeRenderer.Look(playerView, quest == hovered, isSelected, quest.id().equals(keyboardFocus),
                playerView && isNew.test(quest.id()), mark);
    }

    /** Whether the player turned the minimap on; it still only shows when the questline does not fit. */
    boolean showMinimap;
    /** Space kept free under the minimap for the buttons along the bottom of the canvas: 24 at the normal text size. */
    int minimapBottomInset = 24;
    /** Minimap placement this frame, null when it is hidden. */
    private @Nullable MinimapLayout minimap;

    boolean minimapVisible() {
        return minimap != null;
    }

    /** Minimap bounds as "x0,y0,x1,y1", or "none"; for tests. */
    String minimapBounds() {
        return minimap == null ? "none" : minimap.x0() + "," + minimap.y0() + "," + minimap.x1() + "," + minimap.y1();
    }

    /** Camera center in canvas units, rounded; for tests. */
    String cameraPosition() {
        return Math.round(camX) + "," + Math.round(camY);
    }

    /** Minimap bounds {x0, y0, x1, y1} this frame; only meaningful while {@link #minimapVisible()}. */
    int[] minimapRect() {
        return minimap == null ? new int[]{0, 0, 0, 0} : new int[]{minimap.x0(), minimap.y0(), minimap.x1(), minimap.y1()};
    }

    /** Left edge of the minimap this frame, or {@link Integer#MAX_VALUE} when it is hidden. */
    int minimapLeft() {
        return minimap == null ? Integer.MAX_VALUE : minimap.x0();
    }

    boolean minimapContains(double x, double y) {
        return minimap != null && minimap.contains(x, y);
    }

    /** Moves the view so the clicked minimap point is in the middle of the uncovered canvas. */
    void seekMinimap(double mouseX, double mouseY) {
        if (minimap == null) {
            return;
        }
        double x = Math.clamp(mouseX, minimap.x0(), minimap.x1());
        double y = Math.clamp(mouseY, minimap.y0(), minimap.y1());
        camX = minimap.canvasX(x) + (x1 - visibleX1) / 2.0 / zoom;
        camY = minimap.canvasY(y);
        clampCamera();
    }

    /** Whether every quest is inside the uncovered part of the canvas. */
    private boolean fitsOnScreen() {
        double pad = NODE / 2.0 * zoom;
        return screenX(graph.minX()) - pad >= x0 && screenX(graph.maxX()) + pad <= visibleX1
                && screenY(graph.minY()) - pad >= y0 && screenY(graph.maxY()) + pad <= y1;
    }

    private MinimapLayout minimapLayout() {
        int maxWidth = Math.clamp((visibleX1 - x0) / 3, 40, 110);
        int maxHeight = Math.clamp((y1 - y0) / 3, 30, 70);
        return MinimapLayout.fit(graph.minX(), graph.minY(), graph.maxX(), graph.maxY(), GRID, visibleX1 - 5, y1 - minimapBottomInset, maxWidth, maxHeight);
    }

    private boolean isVisible(QuestView quest) {
        double sx = screenX(quest.x() * GRID);
        double sy = screenY(quest.y() * GRID);
        double half = nodeSize(quest) * zoom;
        return sx + half >= x0 && sx - half <= x1 && sy + half >= y0 && sy - half <= y1;
    }

    /** Packmaker canvas background, or null for the theme's paper. Set by the screen every frame. */
    Appearance.@Nullable CanvasBackground background;

    /** Whether the node's center is inside the part of the canvas the detail panel does not cover. */
    private boolean isUncovered(QuestView quest) {
        double sx = screenX(quest.x() * GRID);
        double sy = screenY(quest.y() * GRID);
        return sx >= x0 && sx <= visibleX1 && sy >= y0 && sy <= y1;
    }

    /** Fraction of required objective progress done, 0 when the quest has no required objectives. */
    static float progress(QuestView quest) {
        long done = 0;
        long total = 0;
        for (ObjectiveView objective : quest.objectives()) {
            if (objective.optional()) {
                continue;
            }
            total += objective.count();
            done += Math.min(objective.count(), ClientQuestData.count(quest.id(), objective.id()));
        }
        return total == 0 ? 0 : (float) done / total;
    }
}
