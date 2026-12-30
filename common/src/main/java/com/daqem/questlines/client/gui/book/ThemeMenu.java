package com.daqem.questlines.client.gui.book;

import com.daqem.questlines.book.Appearance;
import com.daqem.questlines.client.BookKeys;
import com.daqem.questlines.client.config.QuestlinesClientConfig;
import com.daqem.questlines.client.data.ClientQuestData;
import com.daqem.questlines.client.gui.GuiUtil;
import com.daqem.questlines.client.gui.Theme;
import com.daqem.questlines.client.gui.theme.ThemeDefinition;
import com.daqem.questlines.client.gui.theme.ThemeManager;
import com.daqem.questlines.client.gui.theme.ThemeSelection;
import com.daqem.questlines.client.gui.theme.ThemeSprite;
import com.daqem.questlines.network.view.QuestlineView;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * The theme picker that opens upwards from the toolbar's Theme button: the pack default first, then each theme the
 * pack allows. It works with the mouse, and with the keyboard through the Themes key, the arrow keys and Enter.
 */
final class ThemeMenu {

    private final BookUi ui;
    private final QuestCanvas canvas;
    private final Supplier<@Nullable QuestlineView> questline;
    private final Consumer<Component> narrate;
    private boolean open;
    /** Highlighted entry while the menu is used with the keyboard, or -1. */
    private int index = -1;
    /** The Theme button {x0, y0, x1, y1} of the last frame, which the menu opens from. */
    private int[] button = new int[4];

    /**
     * @param questline the questline the book shows, whose appearance can choose the pack default
     * @param narrate   reads a menu entry to the player
     */
    ThemeMenu(BookUi ui, QuestCanvas canvas, Supplier<@Nullable QuestlineView> questline, Consumer<Component> narrate) {
        this.ui = ui;
        this.canvas = canvas;
        this.questline = questline;
        this.narrate = narrate;
    }

    /** Themes the player may pick from: the installed themes the pack allows. */
    static List<Identifier> options() {
        return ThemeSelection.options(ClientQuestData.bookAppearance(), ThemeManager.themes().keySet());
    }

    /** The theme of what the book shows: the open questline's, or the book's on the home page. */
    ThemeDefinition current() {
        return ThemeManager.forQuestline(BookSession.home ? null : canvas.questline());
    }

    boolean isOpen() {
        return open;
    }

    String buttonBox() {
        return button[0] + "," + button[1] + "," + button[2] + "," + button[3];
    }

    void setButton(int x0, int y0, int x1, int y1) {
        button = new int[]{x0, y0, x1, y1};
    }

    /** Opens or closes the menu; from the keyboard it highlights the current setting and reads it. */
    void toggle(boolean keyboard) {
        open = !open && options().size() > 1;
        index = open && keyboard ? selection() : -1;
        if (open && keyboard) {
            narrate.accept(label(index));
        }
    }

    /** A mouse press anywhere ends keyboard use of the menu; returns whether the menu was open before it. */
    boolean beforeClick() {
        index = -1;
        return open;
    }

    /** After a click on a book control: one other than the Theme button closes a menu that was already open. */
    void afterControlClick(boolean wasOpen, double x, double y) {
        if (wasOpen && open && !GuiUtil.inside(x, y, button[0], button[1], button[2], button[3])) {
            open = false;
        }
    }

    /** Closes the menu; returns whether it was open. */
    boolean close() {
        boolean wasOpen = open;
        open = false;
        return wasOpen;
    }

    /** Menu index of the current setting: 0 for the pack default, otherwise 1 + the theme's place in the options. */
    private int selection() {
        Identifier chosen = ThemeSelection.parse(QuestlinesClientConfig.THEME.get());
        int place = chosen == null ? -1 : options().indexOf(chosen);
        return place + 1;
    }

    private Component label(int entry) {
        if (entry <= 0) {
            ThemeDefinition pack = ThemeManager.themes().get(ThemeSelection.packChoice(
                    ClientQuestData.bookAppearance(), BookSession.home ? null : questlineAppearance()));
            return Component.translatable("questlines.screen.theme_default", pack != null ? pack.name() : Component.literal("?"));
        }
        Identifier id = options().get(entry - 1);
        ThemeDefinition theme = ThemeManager.themes().get(id);
        return theme != null ? theme.name() : Component.literal(id.toString());
    }

    private @Nullable Appearance questlineAppearance() {
        QuestlineView line = questline.get();
        return line == null ? null : line.appearance();
    }

    private void pick(int entry) {
        List<Identifier> options = options();
        String value = entry <= 0 || entry > options.size() ? "" : options.get(entry - 1).toString();
        QuestlinesClientConfig.THEME.set(value);
        QuestlinesClientConfig.CONFIG.save();
        open = false;
        index = -1;
        narrate.accept(Component.translatable("questlines.narration.theme", label(entry)));
    }

    void render(GuiGraphicsExtractor graphics) {
        int count = options().size() + 1;
        int width = 0;
        for (int i = 0; i < count; i++) {
            width = Math.max(width, ui.font.width(label(i)) + 12);
        }
        int x = Math.min(button[0], canvas.x1 - width - 4);
        int y1 = button[1] - 2;
        int y0 = y1 - count * 15 - 3;
        graphics.blitSprite(GuiPipeline.TEXTURED, Theme.sprite(ThemeSprite.INSET), x - 2, y0, width + 4, y1 - y0);
        int selection = selection();
        for (int i = 0; i < count; i++) {
            int entry = i;
            int by = y0 + 2 + i * 15;
            ui.button(graphics, x, by, width, 14, label(i), i == selection ? BookUi.Style.GOLD : BookUi.Style.SLATE, true,
                    () -> pick(entry));
            if (i == index) {
                ui.focusOutline(graphics, x, by, x + width, by + 14);
            }
        }
    }

    /** Keys while the menu is open: Escape or the Themes key close it, up and down move, Enter picks. */
    boolean keyPressed(KeyEvent event) {
        int count = options().size() + 1;
        if (event.isEscape() || BookKeys.THEMES.matches(event)) {
            open = false;
            index = -1;
            return true;
        }
        GraphNavigation.Direction direction = BookKeyboard.direction(event);
        if (direction == GraphNavigation.Direction.UP || direction == GraphNavigation.Direction.DOWN) {
            int start = index < 0 ? selection() : index;
            index = Math.floorMod(start + (direction == GraphNavigation.Direction.DOWN ? 1 : -1), count);
            narrate.accept(label(index));
            return true;
        }
        if (BookKeys.OPEN.matches(event) && index >= 0) {
            pick(index);
            return true;
        }
        return false;
    }
}
