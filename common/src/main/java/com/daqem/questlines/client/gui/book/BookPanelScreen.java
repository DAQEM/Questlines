package com.daqem.questlines.client.gui.book;

import com.daqem.questlines.client.BookKeys;
import com.daqem.questlines.client.gui.GuiUtil;
import com.daqem.questlines.client.gui.Theme;
import com.daqem.questlines.client.gui.theme.ThemeColor;
import com.daqem.questlines.client.gui.theme.ThemeDefinition;
import com.daqem.questlines.client.gui.theme.ThemeManager;
import com.daqem.questlines.client.gui.theme.ThemeMetric;
import com.daqem.questlines.client.gui.theme.ThemeSprite;
import com.daqem.uilib.gui.AbstractScreen;
import com.daqem.uilib.gui.background.BlurredBackground;
import com.daqem.uilib.gui.background.CombinedBackground;
import com.daqem.uilib.gui.background.DarkenedBackground;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

/**
 * A small page in the book's style that opens on its own, like the party page and the crate opening screen. It draws in
 * the book's theme (frame, paper, title and close button) and gives the page the book's keyboard access: Tab and the
 * arrow keys move through the controls, Enter (or Space) presses the focused one, and the narrator reads each control.
 */
public abstract class BookPanelScreen extends AbstractScreen {

    /** Height of the title row above the paper. */
    public static final int TITLE_HEIGHT = 16;

    protected final BookUi ui = new BookUi();
    protected final int panelWidth;
    protected final int panelHeight;
    protected int left;
    protected int top;
    /** Frame width of the current theme. */
    protected int border = ThemeMetric.BORDER.defaultValue;
    private @Nullable String lastNarration;

    protected BookPanelScreen(Component title, int panelWidth, int panelHeight) {
        super(title);
        this.panelWidth = panelWidth;
        this.panelHeight = panelHeight;
        setBackground(new CombinedBackground(new BlurredBackground(), new DarkenedBackground()));
    }

    @Override
    protected void init() {
        left = (width - panelWidth) / 2;
        top = (height - panelHeight) / 2;
        super.init();
    }

    @Override
    public final void extractRenderState(GuiGraphicsExtractor graphics) {
        ThemeDefinition theme = ThemeManager.forBook();
        ThemeDefinition previous = Theme.enter(theme);
        try {
            border = theme.metric(ThemeMetric.BORDER);
            ui.begin(graphics.mouseX(), graphics.mouseY());
            super.extractRenderState(graphics);
            int right = left + panelWidth;
            graphics.blitSprite(GuiPipeline.TEXTURED, Theme.sprite(ThemeSprite.FRAME), left, top, panelWidth, panelHeight);
            graphics.blitSprite(GuiPipeline.TEXTURED, Theme.sprite(ThemeSprite.PAPER), left + border, top + border + TITLE_HEIGHT,
                    panelWidth - border * 2, panelHeight - border * 2 - TITLE_HEIGHT);
            Component heading = heading().copy().withStyle(ChatFormatting.BOLD);
            graphics.text(font, GuiUtil.ellipsize(font, heading, panelWidth - border * 2 - 20), left + border + 3, top + border + 4,
                    Theme.color(ThemeColor.HEADER_TITLE), false);
            ui.closeButton(graphics, right - border - 11, top + border + 3, this::onClose);
            renderPage(graphics);
            ui.end();
        } finally {
            Theme.restore(previous);
        }
    }

    /** The bold title in the frame above the paper. */
    protected Component heading() {
        return title;
    }

    /** Draws the paper's contents; the theme is active and the click regions go through {@link #ui}. */
    protected abstract void renderPage(GuiGraphicsExtractor graphics);

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_TAB) {
            moveFocus(!event.hasShiftDown());
            return true;
        }
        if (BookKeys.NAVIGATE_DOWN.matches(event) || BookKeys.NAVIGATE_RIGHT.matches(event)) {
            moveFocus(true);
            return true;
        }
        if (BookKeys.NAVIGATE_UP.matches(event) || BookKeys.NAVIGATE_LEFT.matches(event)) {
            moveFocus(false);
            return true;
        }
        if (BookKeys.OPEN.matches(event) || event.key() == InputConstants.KEY_SPACE) {
            if (ui.activateFocused() || activateWithoutFocus()) {
                return true;
            }
        }
        return super.keyPressed(event);
    }

    /** What Enter does when no control has the keyboard focus; returns whether it did something. */
    protected boolean activateWithoutFocus() {
        return false;
    }

    private void moveFocus(boolean forward) {
        Component label = ui.moveFocus(forward);
        if (label != null) {
            narrate(label);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        ui.clearFocus();
        if (event.isLeftMouse() && ui.click(event.x(), event.y())) {
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    /** Reads text with the vanilla narrator (when it is on) and remembers it for tests. */
    protected void narrate(Component text) {
        lastNarration = text.getString();
        if (minecraft != null) {
            minecraft.getNarrator().saySystemNow(text);
        }
    }

    /** Short name of the page for tests. */
    public abstract String pageName();

    /** Flat {@code key=value;} pairs for tests: the page, the focused control and the last narration. */
    public String describeState() {
        Component focus = ui.focusedLabel();
        return "panel=" + pageName() + ";panelFocus=" + (focus == null ? "none" : focus.getString())
                + ";panelNarration=" + (lastNarration == null ? "none" : lastNarration) + ";";
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
