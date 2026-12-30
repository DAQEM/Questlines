package com.daqem.questlines.client.gui.editor;

import com.daqem.questlines.book.parse.BookParser;
import com.daqem.questlines.client.gui.GuiUtil;
import com.daqem.questlines.client.gui.Theme;
import com.daqem.questlines.client.gui.packmaker.PackmakerClient;
import com.daqem.questlines.client.gui.theme.ThemeColor;
import com.daqem.questlines.editor.BulkGenerator;
import com.daqem.questlines.editor.DraftOps;
import com.daqem.questlines.network.ClientboundPackmakerPacket;
import com.daqem.questlines.network.ServerboundPackmakerPacket;
import com.daqem.questlines.network.ServerboundPackmakerPacket.ItemSource;
import com.google.gson.JsonObject;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Bulk generation dialog of the editor (FEATURES.md §7.5): fetches items from an item or block tag, from the outputs of
 * a recipe type (optionally only those in an output tag), or from the container the editor is looking at, previews
 * the quests that {@link BulkGenerator} would make with the chosen objective, layout and chaining, and applies them to
 * the draft as one undo step.
 */
public final class BulkGenerateScreen extends Screen {

    private static final int[] LAYOUTS = {0, 3, 4, 6, 8};
    private static final int CONTROL = 200;
    private static final int ROW = 23;
    private static final int CELL = 22;

    // Remembered between openings so repeated generations are quick.
    private static ItemSource lastSource = ItemSource.TAG;
    private static String lastValue = "";
    private static String lastFilter = "";
    private static BulkGenerator.ObjectiveType lastObjective = BulkGenerator.ObjectiveType.HAVE_ITEM;
    private static int lastLayout = 0;
    private static boolean lastChain = true;

    private final EditorScreen editor;
    private ItemSource source = lastSource;
    private BulkGenerator.ObjectiveType objective = lastObjective;
    private int layout = lastLayout;
    private boolean chain = lastChain;
    private String value = lastValue;
    private String filter = lastFilter;
    private String count = "";
    private String questline;
    private List<BulkGenerator.Entry> entries = List.of();
    private Component status = Component.empty();
    private boolean waiting;
    private @Nullable Button apply;
    private int left;
    private int top;

    BulkGenerateScreen(EditorScreen editor) {
        super(Component.translatable("questlines.bulk.title"));
        this.editor = editor;
        this.questline = "";
    }

    @Override
    protected void init() {
        left = Math.max(8, width / 2 - CONTROL - 10);
        top = Math.max(24, height / 2 - 110);
        int x = left;
        int y = top;
        addRenderableWidget(CycleButton.<ItemSource>builder(s -> Component.translatable("questlines.bulk.source." + id(s)), source)
                .withValues(ItemSource.values())
                .create(x, y, CONTROL, 20, Component.translatable("questlines.bulk.source"), (button, value) -> {
                    source = value;
                    entries = List.of();
                    status = Component.empty();
                    rebuildWidgets();
                }));
        y += ROW;
        if (source != ItemSource.CHEST) {
            EditBox valueBox = box(x, y, Component.translatable("questlines.bulk.value." + id(source)), value, text -> value = text);
            valueBox.setHint(Component.translatable("questlines.bulk.value." + id(source) + ".hint").withStyle(ChatFormatting.DARK_GRAY));
            y += ROW;
        }
        if (source == ItemSource.RECIPE) {
            EditBox filterBox = box(x, y, Component.translatable("questlines.bulk.filter"), filter, text -> filter = text);
            filterBox.setHint(Component.translatable("questlines.bulk.filter.hint").withStyle(ChatFormatting.DARK_GRAY));
            y += ROW;
        }
        addRenderableWidget(CycleButton.<BulkGenerator.ObjectiveType>builder(o -> Component.translatable("questlines.bulk.objective." + o.type), objective)
                .withValues(BulkGenerator.ObjectiveType.values())
                .create(x, y, CONTROL, 20, Component.translatable("questlines.bulk.objective"), (button, value) -> objective = value));
        y += ROW;
        addRenderableWidget(CycleButton.<Integer>builder(this::layoutLabel, layout)
                .withValues(Arrays.stream(LAYOUTS).boxed().toList())
                .create(x, y, CONTROL, 20, Component.translatable("questlines.bulk.layout"), (button, value) -> layout = value));
        y += ROW;
        EditBox countBox = box(x, y, Component.translatable("questlines.bulk.count"), count, text -> count = text.replaceAll("[^0-9]", ""));
        countBox.setHint(Component.translatable("questlines.bulk.count.hint").withStyle(ChatFormatting.DARK_GRAY));
        y += ROW;
        EditBox lineBox = box(x, y, Component.translatable("questlines.bulk.questline"), questline, text -> questline = text.trim());
        lineBox.setHint((editor.navigation.questline() == null ? Component.translatable("questlines.bulk.questline")
                : Component.translatable("questlines.bulk.questline.current", editor.navigation.questline().toString())).withStyle(ChatFormatting.DARK_GRAY));
        y += ROW;
        addRenderableWidget(Checkbox.builder(Component.translatable("questlines.bulk.chain"), font).pos(x, y).selected(chain)
                .onValueChange((box, selected) -> chain = selected).build());
        y += ROW + 4;
        int w = (CONTROL - 8) / 3;
        addRenderableWidget(Button.builder(Component.translatable("questlines.bulk.fetch"), button -> fetch()).bounds(x, y, w, 20).build());
        apply = addRenderableWidget(Button.builder(Component.translatable("questlines.bulk.apply"), button -> apply())
                .bounds(x + w + 4, y, w, 20).build());
        apply.active = !entries.isEmpty();
        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, button -> onClose()).bounds(x + 2 * (w + 4), y, w, 20).build());
    }

    private EditBox box(int x, int y, Component label, String initial, Consumer<String> responder) {
        EditBox box = new EditBox(font, x, y, CONTROL, 20, label);
        box.setMaxLength(200);
        box.setValue(initial);
        box.setResponder(responder);
        addRenderableWidget(box);
        return box;
    }

    private Component layoutLabel(int columns) {
        return columns <= 0 ? Component.translatable("questlines.bulk.layout.row") : Component.translatable("questlines.bulk.layout.grid", columns);
    }

    private void remember() {
        lastSource = source;
        lastValue = value;
        lastFilter = filter;
        lastObjective = objective;
        lastLayout = layout;
        lastChain = chain;
    }

    private void fetch() {
        if (waiting) {
            return;
        }
        remember();
        waiting = true;
        status = Component.translatable("questlines.bulk.fetching");
        PackmakerClient.requestItems(new ServerboundPackmakerPacket.FetchItems(source, value.trim(), filter.trim()), this::received);
    }

    private void received(ClientboundPackmakerPacket.Items result) {
        waiting = false;
        List<BulkGenerator.Entry> list = new ArrayList<>();
        for (ClientboundPackmakerPacket.ItemCount item : result.items()) {
            list.add(new BulkGenerator.Entry(item.item().toString(), displayName(item.item()), item.count()));
        }
        entries = BulkGenerator.merge(list);
        status = result.error().<Component>map(key -> Component.translatable(key).withStyle(ChatFormatting.RED))
                .orElseGet(() -> Component.translatable("questlines.bulk.found", entries.size()));
        if (apply != null) {
            apply.active = !entries.isEmpty();
        }
    }

    /** The name of a source in translation keys and the test report: {@code tag}, {@code recipe} or {@code chest}. */
    private static String id(ItemSource source) {
        return source.name().toLowerCase(Locale.ROOT);
    }

    private static String displayName(Identifier key) {
        Item item = BuiltInRegistries.ITEM.getValue(key);
        return item == null || item == Items.AIR ? "" : new ItemStack(item).getHoverName().getString();
    }

    /** The questline typed in, or the one the editor shows when the box is empty. */
    private @Nullable Identifier targetQuestline() {
        if (questline.isEmpty()) {
            return editor.navigation.questline();
        }
        Identifier line = Identifier.tryParse(questline.toLowerCase(Locale.ROOT));
        if (line == null || line.getPath().isEmpty() || line.getPath().startsWith(BookParser.REWARD_TABLES_PREFIX)
                || line.getPath().equals(BookParser.BOOK_FILE)) {
            return null;
        }
        return line;
    }

    /** The single selected quest in the target questline, which generated quests are placed after. */
    private @Nullable Identifier anchor(Identifier line) {
        if (editor.navigation.selection().size() != 1) {
            return null;
        }
        Identifier selected = editor.navigation.selection().iterator().next();
        return BookParser.questlineIdOf(selected).equals(line) ? selected : null;
    }

    EditorScreen editor() {
        return editor;
    }

    private BulkGenerator.Options options(Identifier line) {
        Identifier anchor = anchor(line);
        double[] start = BulkGenerator.start(editor.history.files, line, anchor);
        int fixed = count.isEmpty() ? 0 : Math.min(1_000_000, Integer.parseInt(count));
        return new BulkGenerator.Options(objective, layout, chain, start[0], start[1], chain ? anchor : null, fixed);
    }

    private void apply() {
        Identifier line = targetQuestline();
        if (line == null) {
            status = Component.translatable("questlines.bulk.error.questline").withStyle(ChatFormatting.RED);
            return;
        }
        if (entries.isEmpty()) {
            return;
        }
        remember();
        JsonObject changes = BulkGenerator.generate(editor.history.files, line, entries, options(line));
        editor.reopen();
        editor.actions.applyGenerated(line, changes);
    }

    @Override
    public void onClose() {
        remember();
        editor.reopen();
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.isConfirmation() && !(getFocused() instanceof EditBox)) {
            apply();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        graphics.centeredText(font, title, width / 2, top - 16, Theme.color(ThemeColor.EDITOR_ACCENT));
        int px0 = left + CONTROL + 12;
        int px1 = width - 8;
        int py0 = top;
        int py1 = Math.min(height - 8, top + 230);
        EditorDialogs.background(graphics, px0, py0, px1 - px0, py1 - py0);
        graphics.text(font, GuiUtil.ellipsize(font, status, px1 - px0 - 8), px0 + 4, py0 + 4, Theme.color(ThemeColor.EDITOR_TEXT), false);
        if (entries.isEmpty()) {
            graphics.centeredText(font, Component.translatable("questlines.bulk.preview.empty"), (px0 + px1) / 2, (py0 + py1) / 2,
                    Theme.color(ThemeColor.EDITOR_TEXT_MUTED));
            return;
        }
        Identifier line = targetQuestline();
        if (line == null) {
            graphics.text(font, Component.translatable("questlines.bulk.error.questline").withStyle(ChatFormatting.RED), px0 + 4, py0 + 16,
                    Theme.color(ThemeColor.EDITOR_ERROR), false);
            return;
        }
        BulkGenerator.Options options = options(line);
        boolean newLine = !DraftOps.questlines(editor.history.files).contains(line);
        graphics.text(font, GuiUtil.ellipsize(font, Component.translatable(newLine ? "questlines.bulk.summary.new" : "questlines.bulk.summary",
                entries.size(), line.toString()), px1 - px0 - 8), px0 + 4, py0 + 16, Theme.color(ThemeColor.EDITOR_TEXT_DIM), false);
        renderPreview(graphics, options, px0 + 6, py0 + 30, px1 - 6, py1 - 6);
    }

    /** The generated quests at their relative positions, with chain arrows, clipped to the preview box. */
    private void renderPreview(GuiGraphicsExtractor graphics, BulkGenerator.Options options, int x0, int y0, int x1, int y1) {
        graphics.enableScissor(x0, y0, x1, y1);
        double scale = CELL / BulkGenerator.SPACING;
        int shown = 0;
        double[] previous = null;
        for (int i = 0; i < entries.size(); i++) {
            double[] p = BulkGenerator.position(options, i);
            int cx = x0 + 10 + (int) Math.round((p[0] - options.x()) * scale);
            int cy = y0 + 10 + (int) Math.round((p[1] - options.y()) * scale);
            if (options.chain() && previous != null) {
                GuiUtil.line(graphics, (float) previous[0], (float) previous[1], cx, cy, 1, Theme.color(ThemeColor.EDGE_HIGHLIGHT));
            }
            previous = new double[]{cx, cy};
            if (cx - 9 > x1 || cy - 9 > y1) {
                continue;
            }
            shown++;
            graphics.fill(cx - 9, cy - 9, cx + 9, cy + 9, Theme.color(ThemeColor.EDITOR_PANEL));
            graphics.outline(cx - 9, cy - 9, 18, 18, Theme.color(ThemeColor.EDITOR_ACCENT));
            Identifier key = Identifier.tryParse(entries.get(i).item());
            Item item = key == null ? null : BuiltInRegistries.ITEM.getValue(key);
            if (item != null && item != Items.AIR) {
                graphics.item(new ItemStack(item), cx - 8, cy - 8);
            }
        }
        graphics.disableScissor();
        if (shown < entries.size()) {
            Component more = Component.translatable("questlines.bulk.more", entries.size() - shown);
            graphics.text(font, more, x1 - font.width(more) - 2, y1 - 10, Theme.color(ThemeColor.EDITOR_TEXT_DIM), true);
        }
    }

    /** Test hook: {@code ;source=tag;entries=3;status=…;}. */
    public String describeState() {
        return ";source=" + id(source) + ";entries=" + entries.size() + ";waiting=" + waiting + ";status=" + status.getString() + ";";
    }
}
