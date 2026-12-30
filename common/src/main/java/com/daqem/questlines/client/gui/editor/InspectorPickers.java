package com.daqem.questlines.client.gui.editor;

import com.daqem.questlines.book.objective.FluidMatcher;
import com.daqem.questlines.book.parse.RichText;
import com.daqem.questlines.editor.ArcCatalog;
import com.daqem.questlines.editor.DraftOps;
import com.daqem.uilib.gui.LayeredScreen;
import com.daqem.uilib.gui.component.EmptyComponent;
import com.daqem.uilib.gui.form.Field;
import com.daqem.uilib.gui.form.Popups;
import com.daqem.uilib.gui.form.RichTextEditor;
import com.daqem.uilib.gui.form.SearchPicker;
import com.daqem.uilib.gui.widget.ButtonWidget;
import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * The popups the inspector opens to choose a value: menus, searchable lists, registry pickers for items, blocks,
 * entities, fluids and effects (with a "use held" or "use target" button), a quest picker and a rich text editor.
 */
final class InspectorPickers {

    private static final com.daqem.uilib.gui.Theme UI = com.daqem.uilib.gui.Theme.DEFAULT;

    private final EditorScreen screen;
    private final InspectorRows rows;
    private final TypeCatalog catalog;
    private final Font font = Minecraft.getInstance().font;

    InspectorPickers(EditorScreen screen, InspectorRows rows, TypeCatalog catalog) {
        this.screen = screen;
        this.rows = rows;
        this.catalog = catalog;
    }

    /** A menu of options beside the inspector, at the mouse height. */
    void menu(Component title, List<String> options, Consumer<String> chosen) {
        List<Popups.Action> actions = new ArrayList<>();
        for (String option : options) {
            actions.add(new Popups.Action(Component.literal(option), () -> chosen.accept(option)));
        }
        int menuHeight = Math.min(screen.height - 20, Math.max(36, actions.size() * 18));
        Popups.menu(screen, rows.x0() + 4, Math.max(4, Math.min(screen.height - menuHeight - 4, screen.ui.mouseY)), rows.controlWidth(), title,
                UI, actions);
    }

    /** A searchable list of plain options. */
    void pickList(Component title, List<String> options, Consumer<JsonElement> chosen) {
        int w = pickerWidth();
        int h = pickerHeight();
        SearchPicker<String> picker = new SearchPicker<>(font, w, h, title, UI, options, Component::literal,
                id -> "", 1, 18, null, value -> {
                    screen.pop();
                    chosen.accept(new JsonPrimitive(value));
                });
        EmptyComponent root = dialog(w + 8, h + 8);
        picker.setPosition(4, 4);
        root.addComponent(picker);
        Popups.show(screen, (screen.width - w) / 2, (screen.height - h) / 2, root);
    }

    /** Picks a type of a catalog group: a menu for short groups, a search for long ones such as Arc conditions. */
    void pickType(String group, Component title, Consumer<String> chosen) {
        List<String> types = catalog.types(group);
        if (types.size() > 12) {
            pickList(title, types, value -> chosen.accept(value.getAsString()));
        } else {
            menu(title, types, chosen);
        }
    }

    /**
     * Picks an id of a kind ({@code item}, {@code block}, {@code quest}, ...). Kinds without a picker take what the
     * player holds or looks at directly.
     */
    void pick(String kind, Component title, Consumer<JsonElement> chosen) {
        int w = pickerWidth();
        int h = pickerHeight();
        Consumer<String> done = value -> {
            screen.pop();
            chosen.accept(new JsonPrimitive(value));
        };
        String held = HeldOrTargeted.of(kind);
        if (kind.equals("arc_action")) {
            pickList(title, catalog.types(ArcCatalog.ACTIONS), chosen);
            return;
        }
        EmptyComponent picker = picker(kind, w, h, title, done);
        if (picker == null) {
            if (held != null) {
                done.accept(held);
            }
            return;
        }
        EmptyComponent root = dialog(w + 8, h + 30);
        picker.setPosition(4, 4);
        root.addComponent(picker);
        if (held != null) {
            Component heldLabel = Component.translatable(kind.equals("block") || kind.equals("entity")
                    ? "questlines.editor.use_target" : "questlines.editor.use_held", held);
            root.addWidget(new ButtonWidget(4, h + 10, w, InspectorRows.CONTROL, heldLabel, b -> done.accept(held)));
        }
        Popups.show(screen, (screen.width - w) / 2, (screen.height - h) / 2, root);
    }

    /** The search picker for a kind, or null when it has none. */
    private @Nullable EmptyComponent picker(String kind, int w, int h, Component title, Consumer<String> done) {
        Consumer<SearchPicker.Choice> id = choice -> done.accept(choice.toString());
        return switch (kind) {
            case "item", "icon" -> SearchPicker.registry(font, w, h, title, UI, BuiltInRegistries.ITEM, true,
                    (Item item) -> item.getName(new ItemStack(item)), ItemStack::new, id);
            case "block" -> SearchPicker.registry(font, w, h, title, UI, BuiltInRegistries.BLOCK, true,
                    Block::getName, (Block block) -> new ItemStack(block.asItem()), id);
            case "entity" -> SearchPicker.registry(font, w, h, title, UI, BuiltInRegistries.ENTITY_TYPE, true,
                    EntityType::getDescription, (EntityType<?> type) -> ItemStack.EMPTY, id);
            case "fluid" -> SearchPicker.registry(font, w, h, title, UI, BuiltInRegistries.FLUID, true,
                    FluidMatcher::name, (Fluid fluid) -> new ItemStack(BuiltInRegistries.ITEM.getValue(fluid.getBucket())), id);
            case "effect" -> SearchPicker.registry(font, w, h, title, UI, BuiltInRegistries.MOB_EFFECT, false,
                    effect -> effect.getDisplayName(), effect -> ItemStack.EMPTY, id);
            case "quest", "focus" -> new SearchPicker<>(font, w, h, title, UI, questIds(), Component::literal,
                    quest -> "", 1, 18, null, done);
            default -> null;
        };
    }

    /** The ids of every quest in the draft, sorted. */
    private List<String> questIds() {
        List<String> ids = new ArrayList<>();
        for (String key : screen.history.files.keySet()) {
            Identifier id = Identifier.tryParse(key);
            if (id != null && DraftOps.isQuest(id)) {
                ids.add(key);
            }
        }
        ids.sort(null);
        return ids;
    }

    /** A rich text editor for a text field, with formatting buttons and a live preview. */
    void richText(Component title, String initial, Consumer<JsonElement> commit) {
        int w = Math.min(screen.width - 20, 360);
        int h = Math.min(screen.height - 20, 200);
        Field<String> value = new Field<>(initial, v -> {
        });
        Identifier from = screen.navigation.selection().size() == 1 ? screen.navigation.selection().iterator().next() : null;
        RichTextEditor editor = new RichTextEditor(font, w, h - 26, title, UI, value, preview(from), formats());
        editor.source().setCharacterLimit(EditorLimits.FIELD);
        EmptyComponent root = dialog(w + 8, h + 8);
        editor.setPosition(4, 4);
        root.addComponent(editor);
        root.addWidget(new ButtonWidget(4, h - 18, w / 2 - 2, InspectorRows.CONTROL + 4, Component.translatable("gui.done"), b -> {
            screen.pop();
            commit.accept(value.get().isEmpty() ? null : new JsonPrimitive(value.get()));
        }));
        root.addWidget(new ButtonWidget(w / 2 + 6, h - 18, w / 2 - 2, InspectorRows.CONTROL + 4, Component.translatable("gui.cancel"), b -> screen.pop()));
        root.setPosition((screen.width - w - 8) / 2, (screen.height - h - 8) / 2);
        screen.push(root, LayeredScreen.Mode.MODAL);
    }

    private static List<RichTextEditor.Format> formats() {
        return List.of(
                new RichTextEditor.Format(Component.literal("B"), "**", "**"),
                new RichTextEditor.Format(Component.literal("I"), "*", "*"),
                new RichTextEditor.Format(Component.literal("U"), "__", "__"),
                new RichTextEditor.Format(Component.literal("S"), "~~", "~~"),
                new RichTextEditor.Format(Component.translatable("questlines.editor.rich.link"), "[[", "]]"),
                new RichTextEditor.Format(Component.translatable("questlines.editor.rich.item"), "{item:", "}"));
    }

    /** Renders rich text line by line as the book would, with links relative to {@code from}. */
    private static Function<String, Component> preview(@Nullable Identifier from) {
        return text -> {
            MutableComponent out = Component.empty();
            String[] lines = text.split("\n", -1);
            for (int i = 0; i < lines.length; i++) {
                if (i > 0) {
                    out.append("\n");
                }
                out.append(RichText.parse(lines[i], from));
            }
            return out;
        };
    }

    private int pickerWidth() {
        return Math.min(screen.width - 20, 260);
    }

    private int pickerHeight() {
        return Math.min(screen.height - 20, 180);
    }

    /** The panel behind a popup: dialog background with an accent outline. */
    private static EmptyComponent dialog(int width, int height) {
        return new EmptyComponent(0, 0, width, height) {
            @Override
            public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, int parentWidth, int parentHeight) {
                EditorDialogs.background(graphics, getTotalX(), getTotalY(), getWidth(), getHeight());
            }
        };
    }
}
