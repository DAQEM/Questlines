package com.daqem.questlines.client.gui.editor;

import com.daqem.questlines.editor.ArcCatalog;
import com.daqem.questlines.book.parse.Definitions;
import com.daqem.questlines.editor.DraftOps;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The nested inspector: editors for values deep inside a quest, opened from a field and stacked with a breadcrumb
 * trail. Lists of typed objects (Arc conditions, Arc rewards, quest rewards), single typed or plain objects and
 * {@code fail_on} triggers each get a form, and any of them can be edited as raw JSON instead.
 */
final class NestedInspector {

    private static final String EDIT_LABEL = "questlines.editor.action.nested";

    /** Fields of an Arc action in {@code fail_on}. */
    private static final JsonObject FAIL_ACTION = JsonParser.parseString("""
            {"action": {"x-picker": "arc_action"}, "conditions": {"type": "array", "x-arc": "condition"}}
            """).getAsJsonObject();

    /** How a nested value is edited: a list of typed objects, one typed or plain object, or {@code fail_on} triggers. */
    enum Nest { LIST, OBJECT, FAIL_ON }

    /**
     * One level of the nested inspector: the value at {@code path} inside the selected quest's document. Typed values
     * take their type from catalog {@code group} ({@code ARC_CONDITION}, {@code ARC_REWARD}, {@code REWARD}); plain
     * objects use {@code spec}.
     */
    record Frame(List<Object> path, Nest kind, @Nullable String group, JsonObject spec, String label) {
    }

    private final EditorScreen screen;
    private final InspectorRows rows;
    private final InspectorPickers pickers;
    private final InspectorFields fields;
    private final InspectorView view;
    private final TypeCatalog catalog;

    NestedInspector(EditorScreen screen, InspectorRows rows, InspectorPickers pickers, InspectorFields fields, InspectorView view,
                    TypeCatalog catalog) {
        this.screen = screen;
        this.rows = rows;
        this.pickers = pickers;
        this.fields = fields;
        this.view = view;
        this.catalog = catalog;
    }

    // ------------------------------------------------------------------ frames

    /** The nested editor for a field of the object at {@code at}, or null when it is edited inline. */
    static @Nullable Frame frameFor(String key, JsonObject schema, QuestPath at) {
        List<Object> path = at.child(key).path();
        boolean list = schema.has("type") && schema.get("type").getAsString().equals("array");
        String arc = schema.has("x-arc") ? schema.get("x-arc").getAsString() : null;
        String nested = schema.has("x-nested") ? schema.get("x-nested").getAsString() : null;
        if ("fail_on".equals(nested)) {
            return new Frame(path, Nest.FAIL_ON, null, new JsonObject(), key);
        }
        if ("rewards".equals(nested)) {
            return new Frame(path, Nest.LIST, Definitions.Kind.REWARD.name(), new JsonObject(), key);
        }
        if (arc == null) {
            return null;
        }
        JsonElement items = schema.get("items");
        if (list && arc.equals("object") && items != null && items.isJsonObject()) {
            schema = items.getAsJsonObject();
        }
        return switch (arc) {
            case "condition" -> new Frame(path, list ? Nest.LIST : Nest.OBJECT, ArcCatalog.CONDITIONS, new JsonObject(), key);
            case "reward" -> new Frame(path, list ? Nest.LIST : Nest.OBJECT, ArcCatalog.REWARDS, new JsonObject(), key);
            case "object" -> list || !schema.has("properties") ? null
                    : new Frame(path, Nest.OBJECT, null, schema.getAsJsonObject("properties"), key);
            default -> null;
        };
    }

    /** The label of the button that opens a nested value. */
    static Component summary(@Nullable JsonElement value) {
        if (value == null || value.isJsonNull()) {
            return Component.translatable("questlines.editor.nested.empty");
        }
        if (value.isJsonArray()) {
            return Component.translatable("questlines.editor.nested.entries", value.getAsJsonArray().size());
        }
        if (value.isJsonObject() && value.getAsJsonObject().has("type")) {
            return Component.translatable("questlines.editor.nested.object", value.getAsJsonObject().get("type").getAsString());
        }
        if (value.isJsonPrimitive()) {
            return Component.translatable("questlines.editor.nested.entries", 1);
        }
        return Component.translatable("questlines.editor.nested.edit");
    }

    // ------------------------------------------------------------------ values

    /** Writes a value deep inside the selected quest as one edit. */
    private void write(QuestPath at, @Nullable JsonElement value, String label, @Nullable String merge, boolean rebuild) {
        JsonObject doc = DraftOps.document(screen.history.files, at.quest());
        if (doc == null) {
            return;
        }
        JsonObject changes = new JsonObject();
        changes.add(at.quest().toString(), JsonPath.set(doc, at.path(), value));
        screen.edit(label, merge, changes, rebuild);
    }

    private void write(QuestPath at, @Nullable JsonElement value, String label) {
        write(at, value, label, null, true);
    }

    private @Nullable JsonElement valueAt(QuestPath at) {
        return JsonPath.get(DraftOps.document(screen.history.files, at.quest()), at.path());
    }

    // ------------------------------------------------------------------ build

    /** The innermost open editor of a quest, below the breadcrumb trail and the back and JSON buttons. */
    void build(Identifier id) {
        Frame frame = view.frames.getLast();
        rows.heading(Component.literal(trail()));
        rows.controls(InspectorRows.CONTROL + 4, List.of(backButton(), modeButton()));
        QuestPath at = new QuestPath(id, frame.path());
        JsonElement value = valueAt(at);
        if (view.frameJson) {
            json(at, value);
            return;
        }
        switch (frame.kind()) {
            case LIST -> list(at, frame.group(), frame.spec(), value);
            case FAIL_ON -> failOn(at, value);
            case OBJECT -> object(at, frame.group(), frame.spec(), value);
        }
    }

    private String trail() {
        StringBuilder trail = new StringBuilder();
        for (Frame level : view.frames) {
            if (!trail.isEmpty()) {
                trail.append(" › ");
            }
            trail.append(level.label());
        }
        return trail.toString();
    }

    private AbstractWidget backButton() {
        return InspectorRows.button(Component.translatable("questlines.editor.nested.back"), rows.controlWidth() / 2 - 1, () -> {
            view.frames.removeLast();
            view.frameEntry = -1;
            view.frameJson = false;
            rows.scrollToTop();
            screen.rebuildPreservingFocus();
        });
    }

    private AbstractWidget modeButton() {
        return InspectorRows.button(Component.translatable(view.frameJson ? "questlines.editor.nested.form" : "questlines.editor.nested.json"),
                rows.controlWidth() / 2 - 1, () -> {
                    view.frameJson = !view.frameJson;
                    screen.rebuildPreservingFocus();
                });
    }

    private void toggleEntry(int index) {
        view.frameEntry = view.frameEntry == index ? -1 : index;
        screen.rebuildPreservingFocus();
    }

    /** The raw JSON fallback for any nested value. */
    private void json(QuestPath at, @Nullable JsonElement value) {
        rows.jsonEditor(value, 90, text -> {
            String trimmed = text.trim();
            write(at, trimmed.isEmpty() ? null : JsonParser.parseString(trimmed), "questlines.editor.action.edit_json");
        }, screen::setStatus);
    }

    /** A list of typed objects (Arc conditions, Arc rewards, quest rewards) with reorder, remove and add. */
    private void list(QuestPath at, @Nullable String group, JsonObject spec, @Nullable JsonElement value) {
        JsonArray list = EditorInspector.arrayOf(value);
        for (int i = 0; i < list.size(); i++) {
            int index = i;
            JsonObject item = InspectorRows.entry(list, i);
            boolean inverted = item.has("inverted") && item.get("inverted").isJsonPrimitive() && item.get("inverted").getAsBoolean();
            String summary = InspectorRows.entryLabel(i, inverted ? "¬ " : "", item);
            rows.listRow(summary, index == view.frameEntry, () -> toggleEntry(index), offset -> moveListEntry(at, index, offset), () -> {
                view.frameEntry = -1;
                write(at.child(index), null, EDIT_LABEL);
            });
            if (view.frameEntry == index) {
                object(at.child(index), group, spec, item);
            }
        }
        rows.control(InspectorRows.button(Component.translatable("questlines.editor.nested.add"), rows.controlWidth(), () ->
                pickers.pickType(group, Component.translatable("questlines.editor.nested.add"), chosen -> {
                    JsonObject created = new JsonObject();
                    created.addProperty("type", chosen);
                    view.frameEntry = list.size();
                    write(at.child(list.size()), created, EDIT_LABEL);
                })));
    }

    private void moveListEntry(QuestPath at, int index, int offset) {
        JsonObject doc = DraftOps.document(screen.history.files, at.quest());
        JsonObject moved = doc == null ? null : JsonPath.move(doc, at.path(), index, offset);
        if (moved != null) {
            JsonObject changes = new JsonObject();
            changes.add(at.quest().toString(), moved);
            if (screen.edit("questlines.editor.action.reorder", changes) && view.frameEntry == index) {
                view.frameEntry = index + offset;
            }
        }
    }

    /** One object: a type picker for typed groups, then its generated fields (which may nest further). */
    private void object(QuestPath at, @Nullable String group, JsonObject spec, @Nullable JsonElement value) {
        JsonObject item = value != null && value.isJsonObject() ? value.getAsJsonObject() : new JsonObject();
        JsonObject form = group == null ? spec : typeHeader(at, group, item);
        fields.fields(form, () -> {
            JsonElement current = valueAt(at);
            return current != null && current.isJsonObject() ? current.getAsJsonObject() : new JsonObject();
        }, (label, merge, updated, rebuild) -> write(at, updated, label, merge, rebuild),
                at.quest() + "@" + JsonPath.describe(at.path()), at);
    }

    /** The type button of a typed object and its description; returns the type's field specs. */
    private JsonObject typeHeader(QuestPath at, String group, JsonObject item) {
        String type = item.has("type") ? item.get("type").getAsString() : "";
        Component typeLabel = Component.translatable("questlines.editor.type", type.isEmpty() ? "?" : type);
        rows.control(InspectorRows.button(typeLabel, rows.controlWidth(), () -> pickers.pickType(group, typeLabel, chosen -> {
            JsonObject replaced = item.deepCopy();
            replaced.addProperty("type", chosen);
            write(at, replaced, "questlines.editor.action.change_type");
        })));
        String description = description(group, type);
        if (description != null) {
            rows.note(Component.translatable(description));
        }
        return catalog.spec(group, type);
    }

    /** The lang key describing an Arc type, if the client knows it. */
    private static @Nullable String description(String group, String type) {
        Identifier id = Identifier.tryParse(type);
        if (id == null || !group.startsWith(ArcCatalog.GROUP_PREFIX)) {
            return null;
        }
        String kind = group.substring(ArcCatalog.GROUP_PREFIX.length()).toLowerCase(Locale.ROOT);
        String key = id.getNamespace() + "." + kind + ".description." + id.getPath();
        return Language.getInstance().has(key) ? key : null;
    }

    // ------------------------------------------------------------------ fail_on

    /** {@code fail_on}: {@code death}, {@code logout} and Arc actions with conditions; a single trigger may stand alone. */
    private void failOn(QuestPath at, @Nullable JsonElement value) {
        boolean array = value != null && value.isJsonArray();
        JsonArray entries = new JsonArray();
        if (array) {
            entries = value.getAsJsonArray();
        } else if (value != null && !value.isJsonNull()) {
            entries.add(value);
        }
        for (int i = 0; i < entries.size(); i++) {
            JsonElement element = entries.get(i);
            failOnRow(at, entries, i);
            if (view.frameEntry == i && element.isJsonObject()) {
                object(array ? at.child(i) : at, null, FAIL_ACTION, element);
            }
        }
        JsonArray current = entries;
        rows.control(InspectorRows.button(Component.translatable("questlines.editor.nested.add"), rows.controlWidth(), () ->
                pickers.menu(Component.translatable("questlines.editor.nested.add"), List.of("death", "logout", "arc"),
                        chosen -> addFailOn(at, current, chosen))));
    }

    private void failOnRow(QuestPath at, JsonArray entries, int index) {
        JsonElement element = entries.get(index);
        String summary = (index + 1) + ". " + (element.isJsonObject()
                ? Component.translatable("questlines.editor.fail_on.action", element.getAsJsonObject().has("action")
                ? element.getAsJsonObject().get("action").getAsString() : "?").getString()
                : element.getAsString());
        rows.listRow(summary, index == view.frameEntry, () -> toggleEntry(index), offset -> moveFailOn(at, entries, index, offset), () -> {
            view.frameEntry = -1;
            JsonArray copy = entries.deepCopy();
            copy.remove(index);
            write(at, copy.isEmpty() ? null : copy, EDIT_LABEL);
        });
    }

    private void moveFailOn(QuestPath at, JsonArray entries, int index, int offset) {
        int target = index + offset;
        if (target < 0 || target >= entries.size()) {
            return;
        }
        JsonArray copy = entries.deepCopy();
        JsonElement moved = copy.remove(index);
        List<JsonElement> items = new ArrayList<>(copy.asList());
        items.add(target, moved);
        JsonArray result = new JsonArray();
        items.forEach(result::add);
        if (view.frameEntry == index) {
            view.frameEntry = target;
        }
        write(at, result, "questlines.editor.action.reorder");
    }

    /** Adds {@code death} or {@code logout}, or an Arc action (opened right away). */
    private void addFailOn(QuestPath at, JsonArray entries, String chosen) {
        JsonArray copy = entries.deepCopy();
        if (chosen.equals("arc")) {
            JsonObject action = new JsonObject();
            action.addProperty("action", "arc:on_death");
            copy.add(action);
            view.frameEntry = copy.size() - 1;
        } else {
            copy.add(chosen);
        }
        write(at, copy, EDIT_LABEL);
    }
}
