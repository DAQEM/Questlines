package com.daqem.questlines.client.gui.editor;

import com.daqem.questlines.client.gui.theme.ThemeColor;
import com.daqem.questlines.client.gui.GuiUtil;
import com.daqem.questlines.client.gui.Theme;
import com.daqem.questlines.editor.Templates;
import com.daqem.questlines.network.ServerboundEditorPacket;
import com.daqem.uilib.gui.component.EmptyComponent;
import com.daqem.uilib.gui.form.VirtualList;
import com.daqem.uilib.gui.widget.ButtonWidget;
import com.daqem.uilib.gui.widget.EditBoxWidget;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * The editor's modal tools and their shared panel: the template browser and the conflict list with a diff view for
 * documents changed both in the draft and on disk. Find and replace is {@link FindReplaceDialog}.
 */
final class EditorDialogs {

    static final int CONTROL = 16;
    static final com.daqem.uilib.gui.Theme UI = com.daqem.uilib.gui.Theme.DEFAULT;
    private static final GsonBuilder PRETTY = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping();

    /** A dialog that shows server data and redraws when it arrives. */
    interface Refreshable {
        void refresh();
    }

    private EditorDialogs() {
    }

    /** A dark panel with a title and painted text lines; widgets are added with positions relative to it. */
    static final class Panel extends EmptyComponent {
        private final Component title;
        private final List<Consumer<GuiGraphicsExtractor>> painters = new ArrayList<>();

        Panel(int width, int height, Component title) {
            super(0, 0, width, height);
            this.title = title;
        }

        void paint(Consumer<GuiGraphicsExtractor> painter) {
            painters.add(painter);
        }

        @Override
        public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, int parentWidth, int parentHeight) {
            background(graphics, getTotalX(), getTotalY(), getWidth(), getHeight());
            Font font = Minecraft.getInstance().font;
            graphics.text(font, title, getTotalX() + 6, getTotalY() + 6, Theme.color(ThemeColor.EDITOR_ACCENT), true);
            painters.forEach(painter -> painter.accept(graphics));
        }
    }

    /** The background of a dialog or popup: the dialog color with a dark accent outline. */
    static void background(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
        graphics.fill(x, y, x + width, y + height, Theme.color(ThemeColor.EDITOR_DIALOG));
        graphics.outline(x, y, width, height, Theme.color(ThemeColor.EDITOR_ACCENT_DARK));
    }

    static Panel panel(EditorScreen screen, int width, int height, Component title) {
        int w = Math.min(screen.width - 20, width);
        int h = Math.min(screen.height - 20, height);
        Panel panel = new Panel(w, h, title);
        panel.setPosition((screen.width - w) / 2, (screen.height - h) / 2);
        return panel;
    }

    static void show(EditorScreen screen, Panel panel, @Nullable Refreshable refreshable, @Nullable EditBoxWidget focus) {
        screen.showDialog(panel, refreshable);
        if (focus != null) {
            screen.setFocused(focus);
        }
    }

    static ButtonWidget button(int x, int y, int width, Component label, Runnable action) {
        return new ButtonWidget(x, y, width, CONTROL + 2, label, b -> action.run());
    }

    static void text(GuiGraphicsExtractor graphics, Panel panel, Component text, int x, int y, int color) {
        Font font = Minecraft.getInstance().font;
        graphics.text(font, GuiUtil.ellipsize(font, text, panel.getWidth() - x - 6), panel.getTotalX() + x, panel.getTotalY() + y, color, false);
    }

    // ------------------------------------------------------------------ templates

    static void templates(EditorScreen screen) {
        Font font = Minecraft.getInstance().font;
        Panel panel = panel(screen, 340, 250, Component.translatable("questlines.editor.template.title"));
        int w = panel.getWidth();
        int h = panel.getHeight();
        VirtualList<JsonObject> list = new VirtualList<>(w - 12, Math.max(20, h - 124), 12, 1,
                Component.translatable("questlines.editor.template.title"), UI, EditorDialogs::templateLabel, template -> {
        });
        list.setPosition(6, 18);
        int below = 18 + list.getHeight() + 4;
        ButtonWidget insert = button(6, below, w / 2 - 9, Component.translatable("questlines.editor.template.insert"), () -> {
            JsonObject chosen = selected(list);
            if (chosen != null) {
                screen.pop();
                screen.actions.insertTemplate(chosen);
            }
        });
        ButtonWidget delete = button(w / 2 + 3, below, w / 2 - 9, Component.translatable("questlines.editor.template.delete"), () -> {
            JsonObject chosen = selected(list);
            if (chosen != null) {
                screen.send(new ServerboundEditorPacket.DeleteTemplate(chosen.get("name").getAsString()));
            }
        });
        EditBoxWidget name = new EditBoxWidget(font, 6, below + 34, w - 12, CONTROL, Component.translatable("questlines.editor.template.name"));
        name.setMaxLength(64);
        name.setHint(Component.translatable("questlines.editor.template.name"));
        ButtonWidget save = button(6, below + 54, w / 2 - 9, Component.translatable("questlines.editor.template.save"), () -> {
            String title = name.getValue().trim();
            if (screen.navigation.selection().isEmpty() || title.isEmpty()) {
                return;
            }
            JsonObject template = Templates.create(screen.history.files, screen.navigation.selection(), title, "");
            if (Templates.quests(template).isEmpty()) {
                return;
            }
            screen.send(new ServerboundEditorPacket.SaveTemplate(Templates.nameOf(title), template.toString()));
            name.setValue("");
        });
        Runnable refresh = () -> {
            List<JsonObject> templates = screen.templates() == null ? List.of() : screen.templates();
            list.setItems(templates);
            insert.active = !templates.isEmpty();
            delete.active = !templates.isEmpty();
            save.active = !screen.navigation.selection().isEmpty() && !name.getValue().isBlank();
        };
        name.setResponder(value -> save.active = !screen.navigation.selection().isEmpty() && !value.isBlank());
        panel.paint(g -> {
            if (screen.templates() == null) {
                text(g, panel, Component.translatable("questlines.editor.template.loading"), 10, 24, Theme.color(ThemeColor.EDITOR_TEXT_MUTED));
            }
            JsonObject chosen = selected(list);
            if (chosen != null && chosen.has("description")) {
                text(g, panel, Component.literal(chosen.get("description").getAsString()), 6, below + 20, Theme.color(ThemeColor.EDITOR_TEXT_DIM));
            }
            Component hint = screen.navigation.selection().isEmpty() ? Component.translatable("questlines.editor.template.select_first")
                    : Component.translatable("questlines.editor.template.save_hint", screen.navigation.selection().size());
            text(g, panel, hint, w / 2 + 3, below + 59, Theme.color(ThemeColor.EDITOR_TEXT_MUTED));
        });
        panel.addWidget(name);
        panel.addWidget(list);
        panel.addWidget(insert);
        panel.addWidget(delete);
        panel.addWidget(save);
        panel.addWidget(button(6, h - 24, w - 12, Component.translatable("questlines.editor.close"), screen::pop));
        refresh.run();
        show(screen, panel, refresh::run, name);
    }

    private static @Nullable JsonObject selected(VirtualList<JsonObject> list) {
        int index = list.selectedIndex();
        return index >= 0 && index < list.items().size() ? list.items().get(index) : null;
    }

    private static Component templateLabel(JsonObject template) {
        String title = template.has("title") ? template.get("title").getAsString() : template.get("name").getAsString();
        return Component.translatable("questlines.editor.template.entry", title, Templates.quests(template).size());
    }

    // ------------------------------------------------------------------ conflicts

    static void conflicts(EditorScreen screen) {
        Panel panel = panel(screen, 340, 220, Component.translatable("questlines.editor.conflicts.title"));
        int w = panel.getWidth();
        int h = panel.getHeight();
        VirtualList<JsonObject> list = new VirtualList<>(w - 12, Math.max(20, h - 92), 12, 1,
                Component.translatable("questlines.editor.conflicts.title"), UI,
                conflict -> Component.literal(conflict.get("id").getAsString()), conflict -> {
        });
        list.setPosition(6, 30);
        int below = 30 + list.getHeight() + 4;
        int third = (w - 18) / 3;
        panel.addWidget(list);
        panel.addWidget(button(6, below, third, Component.translatable("questlines.editor.conflicts.keep_mine"),
                () -> resolve(screen, selected(list), true)));
        panel.addWidget(button(9 + third, below, third, Component.translatable("questlines.editor.conflicts.take_file"),
                () -> resolve(screen, selected(list), false)));
        panel.addWidget(button(12 + third * 2, below, third, Component.translatable("questlines.editor.conflicts.diff"), () -> {
            JsonObject chosen = selected(list);
            if (chosen != null) {
                screen.pop();
                diff(screen, chosen);
            }
        }));
        panel.addWidget(button(6, h - 24, w - 12, Component.translatable("questlines.editor.close"), screen::pop));
        panel.paint(g -> text(g, panel, Component.translatable("questlines.editor.conflicts.hint"), 6, 18, Theme.color(ThemeColor.EDITOR_TEXT_MUTED)));
        Runnable refresh = () -> list.setItems(screen.conflicts());
        refresh.run();
        show(screen, panel, refresh::run, null);
    }

    /** Keeps the draft's version of a conflicting document, or takes the file's. */
    private static void resolve(EditorScreen screen, @Nullable JsonObject conflict, boolean keepMine) {
        Identifier id = conflict == null ? null : Identifier.tryParse(conflict.get("id").getAsString());
        if (id != null) {
            screen.send(new ServerboundEditorPacket.Resolve(id, keepMine));
        }
    }

    private static String pretty(@Nullable JsonElement element) {
        return element == null || element.isJsonNull() ? "" : PRETTY.create().toJson(element);
    }

    /** Line diff of the draft's version (removed lines) against the file's (added lines). */
    static void diff(EditorScreen screen, JsonObject conflict) {
        Panel panel = panel(screen, 420, 260, Component.translatable("questlines.editor.conflicts.diff_title", conflict.get("id").getAsString()));
        int w = panel.getWidth();
        int h = panel.getHeight();
        List<TextDiff.Line> lines = TextDiff.diff(pretty(conflict.get("mine")), pretty(conflict.get("file")));
        VirtualList<TextDiff.Line> list = new VirtualList<>(w - 12, Math.max(20, h - 66), 10, 1,
                Component.translatable("questlines.editor.conflicts.diff"), UI, line -> Component.literal(line.text()), line -> {
        }) {
            @Override
            protected void drawCell(GuiGraphicsExtractor g, TextDiff.Line line, int x, int y, int width, int height, boolean hovered) {
                Font font = Minecraft.getInstance().font;
                int color = switch (line.kind()) {
                    case ADDED -> Theme.color(ThemeColor.EDITOR_SUCCESS);
                    case REMOVED -> Theme.color(ThemeColor.EDITOR_ERROR);
                    case SAME -> Theme.color(ThemeColor.EDITOR_TEXT_DIM);
                };
                if (line.kind() != TextDiff.Kind.SAME) {
                    // A faint band in the line's own color.
                    g.fill(x, y, x + width, y + height, Theme.color(line.kind() == TextDiff.Kind.ADDED
                            ? ThemeColor.EDITOR_SUCCESS : ThemeColor.EDITOR_ERROR, 0x30));
                }
                String prefix = line.kind() == TextDiff.Kind.ADDED ? "+ " : line.kind() == TextDiff.Kind.REMOVED ? "- " : "  ";
                g.text(font, font.plainSubstrByWidth(prefix + line.text(), Math.max(0, width - 6)), x + 3, y + 1, color, false);
            }
        };
        list.setItems(lines);
        list.setPosition(6, 30);
        int third = (w - 18) / 3;
        Identifier id = Identifier.tryParse(conflict.get("id").getAsString());
        panel.addWidget(list);
        panel.addWidget(button(6, h - 24, third, Component.translatable("questlines.editor.conflicts.keep_mine"), () -> {
            screen.pop();
            resolve(screen, conflict, true);
        }));
        panel.addWidget(button(9 + third, h - 24, third, Component.translatable("questlines.editor.conflicts.take_file"), () -> {
            screen.pop();
            resolve(screen, conflict, false);
        }));
        panel.addWidget(button(12 + third * 2, h - 24, third, Component.translatable("questlines.editor.conflicts.back"), () -> {
            screen.pop();
            conflicts(screen);
        }));
        panel.paint(g -> text(g, panel, Component.translatable("questlines.editor.conflicts.legend",
                id == null ? "?" : id.toString()).withStyle(ChatFormatting.GRAY), 6, 18, Theme.color(ThemeColor.EDITOR_TEXT_MUTED)));
        show(screen, panel, null, null);
    }
}
