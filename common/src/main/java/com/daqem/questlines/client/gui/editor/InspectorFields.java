package com.daqem.questlines.client.gui.editor;

import com.daqem.knot.client.viewer.RecipeViewer;
import com.daqem.questlines.client.gui.Theme;
import com.daqem.questlines.client.gui.theme.ThemeColor;
import com.daqem.uilib.gui.widget.ButtonWidget;
import com.daqem.uilib.gui.widget.EditBoxWidget;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Field rows generated from catalog schemas: an enum menu, an on/off/default toggle, a button opening a nested editor,
 * or a typed edit box with a helper (rich text, suggestions or a picker), each with a reset button once set. Unknown
 * keys of a document get a raw JSON box and are kept on save.
 */
final class InspectorFields {

    private static final Set<String> TEXT_FIELDS = Set.of("title", "subtitle", "description", "completion_text", "text", "message", "header");
    private static final String SET_FIELD = "questlines.editor.action.set_field";

    /** Writes an updated document (or value) as an edit. */
    @FunctionalInterface
    interface Writer {
        void write(String label, @Nullable String mergeKey, JsonObject updated, boolean rebuild);
    }

    /** The changes that set a field to a value, or remove it when the value is null. */
    @FunctionalInterface
    interface Changes {
        JsonObject apply(@Nullable JsonElement value);
    }

    /**
     * Where a field's edits go: the changes for a value, the key that merges typing into one undo step, the writer, and
     * (when nested editors may open from it) the location of the field's object.
     */
    record Target(Changes changes, String mergeKey, Writer writer, @Nullable QuestPath nesting) {
    }

    /** An item field that accepts items dragged from a recipe viewer. */
    private record GhostField(EditBoxWidget box, Consumer<JsonElement> commit) {
    }

    /** A field being built: its value, and how a picked value ({@code commit}) and typing ({@code typed}) are written. */
    private record Input(String key, JsonObject schema, @Nullable JsonElement value, Consumer<JsonElement> commit,
                         Consumer<JsonElement> typed) {
    }

    private final EditorScreen screen;
    private final InspectorRows rows;
    private final InspectorPickers pickers;
    private final InspectorView view;
    private final Font font = Minecraft.getInstance().font;
    private final List<GhostField> ghostFields = new ArrayList<>();

    InspectorFields(EditorScreen screen, InspectorRows rows, InspectorPickers pickers, InspectorView view) {
        this.screen = screen;
        this.rows = rows;
        this.pickers = pickers;
        this.view = view;
    }

    /** Forgets the fields of the previous build. */
    void reset() {
        ghostFields.clear();
    }

    /** A writer that applies the changes as they are. */
    Writer direct() {
        return screen::edit;
    }

    static Component label(String key) {
        return Component.translatableWithFallback("questlines.editor.field." + key, prettify(key));
    }

    private static String prettify(String key) {
        String text = key.replace('_', ' ');
        return text.isEmpty() ? key : Character.toUpperCase(text.charAt(0)) + text.substring(1);
    }

    // ------------------------------------------------------------------ rows

    /**
     * Rows for every catalog field plus unknown keys of the document, filtered by the search box. With a
     * {@code nesting}, Arc condition lists, reward lists, {@code fail_on} and Arc objects open nested editors.
     */
    void fields(JsonObject spec, Supplier<JsonObject> doc, Writer writer, String scope, @Nullable QuestPath nesting) {
        JsonObject current = doc.get();
        if (current == null) {
            return;
        }
        Set<String> keys = new LinkedHashSet<>(spec.keySet());
        for (String key : current.keySet()) {
            if (!key.equals("type")) {
                keys.add(key);
            }
        }
        // The search box belongs to the quest tab; nested objects always show every field.
        String query = nesting != null && !nesting.path().isEmpty() ? "" : view.filter.trim().toLowerCase(Locale.ROOT);
        for (String key : keys) {
            if (!query.isEmpty() && !key.contains(query) && !label(key).getString().toLowerCase(Locale.ROOT).contains(query)) {
                continue;
            }
            JsonObject schema = spec.has(key) ? spec.getAsJsonObject(key) : new JsonObject();
            field(key, schema, current.get(key), new Target(replacing(doc, key), scope + "." + key, writer, nesting));
        }
    }

    /** Changes that put a value under {@code key} in the current document, wrapped for {@link #write}. */
    private static Changes replacing(Supplier<JsonObject> doc, String key) {
        return value -> {
            JsonObject base = doc.get();
            JsonObject updated = base == null ? new JsonObject() : base.deepCopy();
            if (value == null) {
                updated.remove(key);
            } else {
                updated.add(key, value);
            }
            JsonObject result = new JsonObject();
            result.add("_", updated);
            return result;
        };
    }

    /** One field row; the control depends on the schema. */
    void field(String key, JsonObject schema, @Nullable JsonElement value, Target target) {
        Consumer<JsonElement> commit = v -> write(target.writer(), SET_FIELD, null, target.changes().apply(v), true);
        Consumer<JsonElement> typed = v -> write(target.writer(), SET_FIELD, target.mergeKey(), target.changes().apply(v), false);
        Input input = new Input(key, schema, value, commit, typed);
        boolean modified = value != null;
        int width = rows.controlWidth() - (modified ? 15 : 0);
        NestedInspector.Frame frame = target.nesting() == null ? null : NestedInspector.frameFor(key, schema, target.nesting());
        List<AbstractWidget> widgets = new ArrayList<>();
        if (frame != null) {
            widgets.add(nestedButton(frame, value, width));
        } else if (schema.has("enum")) {
            widgets.add(enumButton(input, width));
        } else if (schema.has("type") && schema.get("type").getAsString().equals("boolean")) {
            widgets.add(booleanButton(input, width));
        } else {
            widgets.addAll(textControls(input, width));
        }
        if (modified) {
            ButtonWidget reset = InspectorRows.button(Component.literal("×"), 14, () -> commit.accept(null));
            reset.setTooltip(Tooltip.create(Component.translatable("questlines.editor.reset")));
            widgets.add(reset);
        }
        rows.field(label(key), modified, widgets, key);
    }

    private static void write(Writer writer, String label, @Nullable String mergeKey, JsonObject result, boolean rebuild) {
        writer.write(label, mergeKey, result.has("_") ? result.getAsJsonObject("_") : result, rebuild);
    }

    // ------------------------------------------------------------------ controls

    /** Opens the nested editor of the field; its label summarises the value. */
    private AbstractWidget nestedButton(NestedInspector.Frame frame, @Nullable JsonElement value, int width) {
        return InspectorRows.button(NestedInspector.summary(value), width, () -> {
            view.frames.add(frame);
            view.frameEntry = -1;
            rows.scrollToTop();
            screen.rebuildPreservingFocus();
        });
    }

    private AbstractWidget enumButton(Input input, int width) {
        List<String> options = new ArrayList<>();
        input.schema().getAsJsonArray("enum").forEach(e -> options.add(e.getAsString()));
        JsonElement value = input.value();
        Component shown = value == null ? Component.translatable("questlines.editor.default")
                : Component.literal(value.isJsonPrimitive() ? value.getAsString() : value.toString());
        return InspectorRows.button(shown, width, () -> pickers.menu(label(input.key()), options,
                chosen -> input.commit().accept(new JsonPrimitive(chosen))));
    }

    /** Cycles default → on → off → default. */
    private AbstractWidget booleanButton(Input input, int width) {
        JsonElement value = input.value();
        Component shown = value == null ? Component.translatable("questlines.editor.default")
                : Component.translatable(value.getAsBoolean() ? "options.on" : "options.off");
        return InspectorRows.button(shown, width, () -> {
            if (value == null) {
                input.commit().accept(new JsonPrimitive(true));
            } else if (value.isJsonPrimitive() && value.getAsBoolean()) {
                input.commit().accept(new JsonPrimitive(false));
            } else {
                input.commit().accept(null);
            }
        });
    }

    /** A typed edit box, followed by a helper button when the field has one. */
    private List<AbstractWidget> textControls(Input input, int width) {
        String key = input.key();
        JsonObject schema = input.schema();
        String picker = schema.has("x-picker") ? schema.get("x-picker").getAsString() : null;
        List<String> suggestions = suggestionsOf(schema);
        boolean rich = TEXT_FIELDS.contains(key) && (input.value() == null || input.value().isJsonPrimitive());
        boolean helper = picker != null || !suggestions.isEmpty() || rich || isPickable(key);
        EditBoxWidget box = editBox(input, width - (helper ? 15 : 0));
        List<AbstractWidget> widgets = new ArrayList<>();
        widgets.add(box);
        if (rich) {
            String initial = input.value() == null ? "" : input.value().getAsString();
            widgets.add(InspectorRows.button(Component.literal("✎"), 14, () -> pickers.richText(label(key), initial, input.commit())));
        } else if (!suggestions.isEmpty()) {
            widgets.add(InspectorRows.button(Component.literal("…"), 14, () -> pickers.pickList(label(key), suggestions, input.commit())));
        } else if (picker != null || isPickable(key)) {
            String kind = picker != null ? picker : key;
            if (kind.equals("item") || kind.equals("icon")) {
                ghostFields.add(new GhostField(box, input.commit()));
            }
            widgets.add(InspectorRows.button(Component.literal("…"), 14, () -> pickers.pick(kind, label(key), input.commit())));
        }
        return widgets;
    }

    /** The edit box: typing writes valid input at once and marks invalid input red. */
    private EditBoxWidget editBox(Input input, int width) {
        EditBoxWidget box = new EditBoxWidget(font, width, InspectorRows.CONTROL, label(input.key()));
        box.setMaxLength(EditorLimits.FIELD);
        box.setValue(FieldText.text(input.value()));
        box.moveCursorToStart(false);
        JsonObject schema = input.schema();
        String expected = schema.has("type") ? schema.get("type").getAsString() : null;
        box.setResponder(text -> {
            List<Component> errors = new ArrayList<>();
            JsonElement parsed = FieldText.parse(text, expected, errors, schema);
            box.setInputValidationErrors(errors);
            box.setTextColor(errors.isEmpty() ? EditBox.DEFAULT_TEXT_COLOR : Theme.color(ThemeColor.EDITOR_ERROR));
            if (errors.isEmpty()) {
                input.typed().accept(parsed);
            }
        });
        return box;
    }

    private static boolean isPickable(String key) {
        return switch (key) {
            case "item", "icon", "block", "entity", "quest", "focus", "effect", "dimension", "biome", "fluid" -> true;
            default -> false;
        };
    }

    private static List<String> suggestionsOf(JsonObject schema) {
        if (!schema.has("x-suggestions") || !schema.get("x-suggestions").isJsonArray()) {
            return List.of();
        }
        List<String> out = new ArrayList<>();
        for (JsonElement element : schema.getAsJsonArray("x-suggestions")) {
            if (element.isJsonPrimitive()) {
                out.add(element.getAsString());
            }
        }
        return out;
    }

    /** Drop targets for an item dragged from JEI or REI: every visible item field, which then takes the item's id. */
    List<RecipeViewer.Target> ghostTargets(ItemStack stack) {
        List<RecipeViewer.Target> targets = new ArrayList<>();
        for (GhostField field : ghostFields) {
            EditBoxWidget box = field.box();
            if (!rows.shows(box)) {
                continue;
            }
            targets.add(new RecipeViewer.Target(new Rect2i(box.getX(), box.getY(), box.getWidth(), box.getHeight()),
                    dropped -> field.commit().accept(new JsonPrimitive(BuiltInRegistries.ITEM.getKey(dropped.getItem()).toString()))));
        }
        return targets;
    }
}
