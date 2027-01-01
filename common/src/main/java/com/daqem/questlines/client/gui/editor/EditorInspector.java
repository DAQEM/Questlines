package com.daqem.questlines.client.gui.editor;

import com.daqem.knot.client.viewer.RecipeViewer;
import com.daqem.questlines.book.parse.BookParser;
import com.daqem.questlines.client.gui.GuiUtil;
import com.daqem.questlines.client.gui.Theme;
import com.daqem.questlines.client.gui.theme.ThemeColor;
import com.daqem.questlines.book.parse.Definitions;
import com.daqem.questlines.editor.DraftOps;
import com.daqem.uilib.gui.widget.ButtonWidget;
import com.daqem.uilib.gui.widget.EditBoxWidget;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * The editor's inspector panel. Forms are generated from the type catalog the server sends (field names with a JSON
 * schema fragment), so add-on types registered through {@code QuestlinesApi} are editable without client code.
 * Unknown keys found in a document are shown as raw JSON fields and kept on save.
 *
 * <p>This class picks what to show for the selection: the questline, a bulk form for several quests, or a quest's
 * tabs (fields, objectives, rewards, raw JSON). {@link InspectorRows} lays the rows out, {@link InspectorFields}
 * builds field rows, {@link NestedInspector} edits values deep inside a quest and {@link InspectorPickers} opens the
 * popups that choose values.</p>
 */
final class EditorInspector {

    private static final List<String> TABS = List.of("quest", "objectives", "rewards", "json");
    /** Shared by every inspector, so tabs, search and nested editors survive rebuilds and new editor screens. */
    private static final InspectorView VIEW = new InspectorView();

    private final EditorScreen screen;
    private final Font font = Minecraft.getInstance().font;
    private final TypeCatalog catalog;
    private final InspectorRows rows = new InspectorRows();
    private final InspectorPickers pickers;
    private final InspectorFields fields;
    private final NestedInspector nested;
    private @Nullable Identifier lastSelected;
    private @Nullable EditBoxWidget searchBox;

    EditorInspector(EditorScreen screen) {
        this.screen = screen;
        this.catalog = new TypeCatalog(screen.catalog);
        this.pickers = new InspectorPickers(screen, rows, catalog);
        this.fields = new InspectorFields(screen, rows, pickers, VIEW);
        this.nested = new NestedInspector(screen, rows, pickers, fields, VIEW, catalog);
    }

    @Nullable EditBoxWidget searchBox() {
        return searchBox;
    }

    boolean contains(double x, double y) {
        return rows.contains(x, y);
    }

    boolean scroll(double amount) {
        return rows.scroll(amount);
    }

    /** See {@link InspectorView#focus}. */
    void focus(@Nullable String field) {
        VIEW.focus(field);
    }

    /** Drop targets for an item dragged from JEI or REI onto an item field. */
    List<RecipeViewer.Target> ghostTargets(ItemStack stack) {
        return fields.ghostTargets(stack);
    }

    void render(GuiGraphicsExtractor graphics) {
        rows.render(graphics, VIEW);
    }

    static JsonArray arrayOf(@Nullable JsonElement element) {
        if (element != null && element.isJsonArray()) {
            return element.getAsJsonArray();
        }
        return new JsonArray();
    }

    // ------------------------------------------------------------------ build

    void build(int x0, int y0, int width, int height) {
        rows.reset(x0, y0, width, height);
        fields.reset();
        searchBox = null;
        Identifier selected = screen.navigation.selection().size() == 1 ? screen.navigation.selection().iterator().next() : null;
        if (selected == null || !selected.equals(lastSelected)) {
            VIEW.closeNested();
            if (!Objects.equals(selected, lastSelected)) {
                rows.scrollToTop();
            }
        }
        lastSelected = selected;
        if (screen.navigation.selection().size() > 1) {
            buildBulk();
        } else if (selected != null) {
            buildQuest(selected);
        } else if (screen.navigation.questline() != null) {
            buildQuestline(screen.navigation.questline());
        } else {
            rows.heading(Component.translatable("questlines.editor.inspector.empty"));
        }
        rows.finish(screen::addInspectorWidget, VIEW.takeScrollTarget());
    }

    private void origin(Identifier id) {
        String origin = screen.origin(id);
        if (origin != null) {
            rows.note(Component.translatable("questlines.editor.inspector.origin", origin));
        }
    }

    /** A writer that stores the updated object as the whole document {@code file}. */
    private InspectorFields.Writer document(Identifier file) {
        return (label, merge, updated, rebuild) -> {
            JsonObject changes = new JsonObject();
            changes.add(file.toString(), updated);
            screen.edit(label, merge, changes, rebuild);
        };
    }

    private void buildQuestline(Identifier line) {
        Identifier file = line.withSuffix("/" + BookParser.QUESTLINE_FILE);
        rows.heading(Component.translatable("questlines.editor.inspector.questline", line.toString()));
        origin(file);
        Supplier<JsonObject> doc = () -> {
            JsonObject existing = DraftOps.document(screen.history.files, file);
            return existing == null ? new JsonObject() : existing;
        };
        fields.fields(catalog.spec(Definitions.Kind.LINE.name(), "line"), doc, document(file), "line", null);
    }

    /** The simple fields of the quest spec, set on every selected quest at once; a field shows its value when all agree. */
    private void buildBulk() {
        rows.heading(Component.translatable("questlines.editor.inspector.bulk", screen.navigation.selection().size()));
        rows.note(Component.translatable("questlines.editor.inspector.bulk_hint"));
        for (var entry : catalog.spec(Definitions.Kind.QUEST.name(), "quest").entrySet()) {
            JsonObject schema = entry.getValue().getAsJsonObject();
            boolean simple = schema.has("enum") || (schema.has("type") && !schema.get("type").getAsString().equals("array"));
            if (!simple) {
                continue;
            }
            String key = entry.getKey();
            fields.field(key, schema, sharedValue(key), new InspectorFields.Target(value -> {
                JsonObject changes = new JsonObject();
                for (Identifier id : screen.navigation.selection()) {
                    DraftOps.set(screen.history.files, id, key, value).entrySet().forEach(e -> changes.add(e.getKey(), e.getValue()));
                }
                return changes;
            }, "bulk." + key, fields.direct(), null));
        }
    }

    /** The value of a key when every selected quest has the same one, else null. */
    private @Nullable JsonElement sharedValue(String key) {
        JsonElement shared = null;
        boolean same = true;
        Identifier first = screen.navigation.selection().iterator().next();
        for (Identifier id : screen.navigation.selection()) {
            JsonObject doc = DraftOps.document(screen.history.files, id);
            JsonElement value = doc == null ? null : doc.get(key);
            if (shared == null && id.equals(first)) {
                shared = value;
            } else if (!Objects.equals(shared, value)) {
                same = false;
            }
        }
        return same ? shared : null;
    }

    private void buildQuest(Identifier id) {
        JsonObject doc = DraftOps.document(screen.history.files, id);
        if (doc == null) {
            return;
        }
        rows.heading(Component.literal(id.toString()));
        origin(id);
        String holder = screen.others.holder(id);
        if (holder != null) {
            // Soft lock: another editor has this quest; editing it here could overwrite their changes.
            rows.note(Component.translatable("questlines.editor.lock.held", holder).withStyle(ChatFormatting.GOLD));
            rows.control(InspectorRows.button(Component.translatable("questlines.editor.lock.take_over"), rows.controlWidth(),
                    () -> screen.others.takeOver(List.of(id))));
            return;
        }
        if (!VIEW.frames.isEmpty()) {
            nested.build(id);
            return;
        }
        tabs();
        switch (VIEW.tab) {
            case "objectives" -> buildList(id, "objectives", Definitions.Kind.OBJECTIVE.name());
            case "rewards" -> buildList(id, "rewards", Definitions.Kind.REWARD.name());
            case "json" -> buildJson(id, doc);
            default -> buildFields(id);
        }
    }

    private void tabs() {
        List<AbstractWidget> tabs = new ArrayList<>();
        int tabWidth = (rows.controlWidth() + 4) / TABS.size();
        for (String name : TABS) {
            ButtonWidget button = InspectorRows.button(Component.translatable("questlines.editor.tab." + name), tabWidth - 1, () -> {
                VIEW.tab = name;
                VIEW.entry = -1;
                VIEW.frames.clear();
                rows.scrollToTop();
                screen.rebuildPreservingFocus();
            });
            button.active = !VIEW.tab.equals(name);
            tabs.add(button);
        }
        rows.controls(InspectorRows.CONTROL + 4, tabs);
    }

    /** The quest tab: a search box over the quest's fields. */
    private void buildFields(Identifier id) {
        EditBoxWidget search = new EditBoxWidget(font, rows.controlWidth(), InspectorRows.CONTROL, Component.translatable("questlines.editor.search"));
        search.setHint(Component.translatable("questlines.editor.search"));
        search.setValue(VIEW.filter);
        search.setResponder(value -> {
            if (!value.equals(VIEW.filter)) {
                VIEW.filter = value;
                screen.rebuildPreservingFocus();
            }
        });
        rows.control(search);
        searchBox = search;
        fields.fields(catalog.spec(Definitions.Kind.QUEST.name(), "quest"), () -> DraftOps.document(screen.history.files, id), document(id), id.toString(),
                QuestPath.root(id));
    }

    private void buildJson(Identifier id, JsonObject doc) {
        rows.jsonEditor(doc, 80, text -> {
            JsonElement parsed = JsonParser.parseString(text);
            if (!parsed.isJsonObject()) {
                throw new IllegalArgumentException("Expected an object");
            }
            JsonObject changes = new JsonObject();
            changes.add(id.toString(), parsed);
            screen.edit("questlines.editor.action.edit_json", changes);
        }, screen::setStatus);
    }

    // ------------------------------------------------------------------ objectives and rewards

    /** The objectives or rewards tab: the entries, the open entry's form, an add button and a preview. */
    private void buildList(Identifier id, String key, String kind) {
        JsonArray list = arrayOf(DraftOps.document(screen.history.files, id).get(key));
        for (int i = 0; i < list.size(); i++) {
            JsonObject item = InspectorRows.entry(list, i);
            listEntry(id, key, i, InspectorRows.entryLabel(i, "", item));
            if (VIEW.entry == i) {
                openEntry(id, key, kind, i, item);
            }
        }
        rows.control(InspectorRows.button(Component.translatable("questlines.editor.add_" + key), rows.controlWidth(), () ->
                pickers.menu(Component.translatable("questlines.editor.add_" + key), catalog.types(kind), chosen -> {
                    JsonObject created = new JsonObject();
                    created.addProperty("type", chosen);
                    VIEW.entry = list.size();
                    screen.edit("questlines.editor.action.add_" + key, DraftOps.setListEntry(screen.history.files, id, key, -1, created));
                })));
        preview(id, key);
    }

    private void listEntry(Identifier id, String key, int index, String summary) {
        rows.listRow(summary, VIEW.entry == index, () -> {
            VIEW.entry = VIEW.entry == index ? -1 : index;
            screen.rebuildPreservingFocus();
        }, offset -> {
            if (screen.edit("questlines.editor.action.reorder", DraftOps.moveListEntry(screen.history.files, id, key, index, offset)) && VIEW.entry == index) {
                VIEW.entry = index + offset;
            }
        }, () -> {
            VIEW.entry = -1;
            screen.edit("questlines.editor.action.remove_" + key, DraftOps.setListEntry(screen.history.files, id, key, index, null));
        });
    }

    /** The open entry: its type button and the type's fields. */
    private void openEntry(Identifier id, String key, String kind, int index, JsonObject item) {
        String type = InspectorRows.typeOf(item);
        Component typeLabel = Component.translatable("questlines.editor.type", type);
        rows.control(InspectorRows.button(typeLabel, rows.controlWidth(), () ->
                pickers.menu(typeLabel, catalog.types(kind), chosen -> {
                    JsonObject replaced = item.deepCopy();
                    replaced.addProperty("type", chosen);
                    screen.edit("questlines.editor.action.change_type", DraftOps.setListEntry(screen.history.files, id, key, index, replaced));
                })));
        Supplier<JsonObject> entry = () -> {
            JsonObject current = DraftOps.document(screen.history.files, id);
            JsonArray entries = arrayOf(current == null ? null : current.get(key));
            return index < entries.size() && entries.get(index).isJsonObject() ? entries.get(index).getAsJsonObject() : new JsonObject();
        };
        fields.fields(catalog.spec(kind, type), entry, (label, merge, updated, rebuild) -> screen.edit(label, merge,
                DraftOps.setListEntry(screen.history.files, id, key, index, updated), rebuild), id + "#" + key + index,
                QuestPath.root(id).child(key).child(index));
    }

    /** How the book will show the list, or a note when the draft cannot be previewed. */
    private void preview(Identifier id, String key) {
        Map<String, List<DraftPreview.Line>> preview = DraftPreview.lines(screen.history.files, id);
        rows.heading(Component.translatable("questlines.editor.preview"));
        if (preview.isEmpty()) {
            rows.note(Component.translatable("questlines.editor.preview.invalid"));
        }
        for (DraftPreview.Line line : preview.getOrDefault(key, List.of())) {
            rows.painted(18, (g, x, y, w) -> {
                ItemStack icon = GuiUtil.icon(line.icon());
                GuiUtil.item(g, icon, x + 12, y + 8, 0.75F);
                g.text(font, GuiUtil.ellipsize(font, line.text(), w - 26), x + 22, y + 4, Theme.color(ThemeColor.EDITOR_TEXT), false);
            });
        }
    }
}
