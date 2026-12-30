package com.daqem.questlines.client.gui.editor;

import com.daqem.questlines.client.gui.Theme;
import com.daqem.questlines.client.gui.theme.ThemeColor;
import com.daqem.questlines.editor.FindReplace;
import com.daqem.uilib.gui.form.VirtualList;
import com.daqem.uilib.gui.widget.ButtonWidget;
import com.daqem.uilib.gui.widget.EditBoxWidget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * The editor's find and replace dialog: text, item or quest references across the draft, with the matches listed
 * and one Replace all. The mode and match-case choice are remembered for the next dialog until the game closes.
 */
final class FindReplaceDialog {

    /** The choices a dialog starts with. */
    private record Options(FindReplace.Mode mode, boolean matchCase) {
    }

    private static Options remembered = new Options(FindReplace.Mode.TEXT, false);

    private final EditorScreen screen;
    private final EditorDialogs.Panel panel;
    private final EditBoxWidget find;
    private final EditBoxWidget replace;
    private final ButtonWidget modeButton;
    private final ButtonWidget caseButton;
    private final VirtualList<FindReplace.Match> list;
    private final ButtonWidget apply;
    private FindReplace.Mode mode = remembered.mode();
    private boolean matchCase = remembered.matchCase();
    private FindReplace.@Nullable Result result;

    private FindReplaceDialog(EditorScreen screen) {
        this.screen = screen;
        Font font = Minecraft.getInstance().font;
        panel = EditorDialogs.panel(screen, 380, 250, Component.translatable("questlines.editor.find.title"));
        int w = panel.getWidth();
        int h = panel.getHeight();
        modeButton = EditorDialogs.button(6, 18, (w - 18) / 2, Component.empty(), this::nextMode);
        caseButton = EditorDialogs.button(w / 2 + 3, 18, (w - 18) / 2, Component.empty(), this::toggleCase);
        find = new EditBoxWidget(font, 6, 50, w - 12, EditorDialogs.CONTROL, Component.translatable("questlines.editor.find.find"));
        find.setMaxLength(EditorLimits.FIELD);
        replace = new EditBoxWidget(font, 6, 80, w - 12, EditorDialogs.CONTROL, Component.translatable("questlines.editor.find.replace"));
        replace.setMaxLength(EditorLimits.FIELD);
        if (mode == FindReplace.Mode.QUEST && screen.navigation.selection().size() == 1) {
            find.setValue(screen.navigation.selection().iterator().next().toString());
        }
        list = new VirtualList<>(w - 12, Math.max(20, h - 142), 11, 1, Component.translatable("questlines.editor.find.matches"),
                EditorDialogs.UI, FindReplaceDialog::matchLabel, this::jumpTo);
        list.setPosition(6, 112);
        apply = EditorDialogs.button(6, h - 24, w / 2 - 9, Component.translatable("questlines.editor.find.replace_all", 0), this::replaceAll);
        find.setResponder(value -> update());
        replace.setResponder(value -> update());
        panel.paint(this::paint);
        panel.addWidget(find);
        panel.addWidget(replace);
        panel.addWidget(modeButton);
        panel.addWidget(caseButton);
        panel.addWidget(list);
        panel.addWidget(apply);
        panel.addWidget(EditorDialogs.button(w / 2 + 3, h - 24, w / 2 - 9, Component.translatable("questlines.editor.close"), screen::pop));
        update();
    }

    /** Opens the dialog over the editor, with the find box focused. */
    static void open(EditorScreen screen) {
        FindReplaceDialog dialog = new FindReplaceDialog(screen);
        EditorDialogs.show(screen, dialog.panel, null, dialog.find);
    }

    private static Component matchLabel(FindReplace.Match match) {
        return Component.literal(match.document().getPath() + (match.path().isEmpty() ? "" : " [" + match.path() + "]") + ": "
                + match.before() + " → " + match.after());
    }

    private void jumpTo(FindReplace.Match match) {
        screen.pop();
        screen.jumpTo(match.document(), match.path().isEmpty() ? null : match.path());
    }

    private void nextMode() {
        mode = FindReplace.Mode.values()[(mode.ordinal() + 1) % FindReplace.Mode.values().length];
        update();
    }

    private void toggleCase() {
        matchCase = !matchCase;
        update();
    }

    /** Runs the search again after any change, and remembers the choices for the next dialog. */
    private void update() {
        remembered = new Options(mode, matchCase);
        modeButton.setMessage(Component.translatable("questlines.editor.find.mode." + mode.name().toLowerCase(Locale.ROOT)));
        caseButton.setMessage(Component.translatable(matchCase ? "questlines.editor.find.case_on" : "questlines.editor.find.case_off"));
        caseButton.active = mode == FindReplace.Mode.TEXT;
        FindReplace.Result found = FindReplace.run(screen.history.files, mode, find.getValue(), replace.getValue(), matchCase);
        result = found;
        list.setItems(found.matches());
        apply.setMessage(Component.translatable("questlines.editor.find.replace_all", found.matches().size()));
        apply.active = found.error() == null && !found.changes().isEmpty();
    }

    private void replaceAll() {
        FindReplace.Result found = result;
        if (found == null || found.changes().isEmpty()) {
            return;
        }
        int count = found.matches().size();
        screen.pop();
        if (screen.edit("questlines.editor.action.replace", found.changes())) {
            screen.setStatus(Component.translatable("questlines.editor.find.replaced", count));
        }
    }

    private void paint(GuiGraphicsExtractor graphics) {
        EditorDialogs.text(graphics, panel, Component.translatable("questlines.editor.find.find"), 6, 40, Theme.color(ThemeColor.EDITOR_TEXT));
        EditorDialogs.text(graphics, panel, Component.translatable("questlines.editor.find.replace"), 6, 70, Theme.color(ThemeColor.EDITOR_TEXT));
        FindReplace.Result found = result;
        Component summary;
        int color = Theme.color(ThemeColor.EDITOR_TEXT_MUTED);
        if (found == null || find.getValue().isEmpty()) {
            summary = Component.translatable("questlines.editor.find.hint." + mode.name().toLowerCase(Locale.ROOT));
        } else if (found.error() != null) {
            summary = Component.translatable(found.error());
            color = Theme.color(ThemeColor.EDITOR_ERROR);
        } else {
            summary = Component.translatable("questlines.editor.find.summary", found.matches().size(), found.changes().size());
            color = Theme.color(ThemeColor.EDITOR_TEXT);
        }
        EditorDialogs.text(graphics, panel, summary, 6, 100, color);
    }
}
