package com.daqem.questlines.client.gui.book;

import com.daqem.uilib.gui.widget.EditBoxWidget;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import org.jetbrains.annotations.Nullable;

/**
 * A borderless text field drawn at the book's text scale, for the sidebar search. The field keeps its top-left corner
 * on screen and works in unscaled units from there: it is {@code width / scale} wide inside, drawn through a pose scale
 * around that corner and clipped to its box, and pointer positions are mapped back the same way, so clicks and drags
 * place the cursor under the pointer. At 1x it is a plain {@link EditBoxWidget}.
 *
 * <p>The field draws its hint itself: vanilla always gives the hint a drop shadow, even with
 * {@link #setTextShadow(boolean) setTextShadow(false)}, and this one follows that setting.</p>
 */
final class ScaledEditBox extends EditBoxWidget {

    private float scale = 1.0F;
    private int screenWidth;
    private int screenHeight;
    private final Font font;
    private @Nullable Component hint;
    private boolean canChangeValue = true;
    private boolean textShadow = true;

    ScaledEditBox(Font font, int x, int y, int width, int height, Component title) {
        super(font, x, y, width, height, title);
        this.font = font;
        this.screenWidth = width;
        this.screenHeight = height;
    }

    /**
     * Places the field: its top-left corner at {@code x, y} on screen, {@code width} by {@code height} screen pixels
     * at the given text scale (10 high at 1x, the line height of the unscaled font plus one).
     */
    void place(int x, int y, int width, int height, float scale) {
        this.scale = scale;
        this.screenWidth = width;
        this.screenHeight = height;
        setX(x);
        setY(y);
        setWidth(Math.max(1, (int) (width / scale)));
        setHeight(Math.max(1, Math.round(height / scale)));
    }

    float scale() {
        return scale;
    }

    private double unscaleX(double x) {
        return getX() + (x - getX()) / scale;
    }

    private double unscaleY(double y) {
        return getY() + (y - getY()) / scale;
    }

    private MouseButtonEvent unscale(MouseButtonEvent event) {
        return scale == 1.0F ? event : new MouseButtonEvent(unscaleX(event.x()), unscaleY(event.y()), event.buttonInfo());
    }

    @Override
    public void setHint(Component hint) {
        // As vanilla: a hint without any style is dark gray.
        this.hint = hint.getStyle().equals(Style.EMPTY) ? hint.copy().withStyle(DEFAULT_HINT_STYLE) : hint;
    }

    @Override
    public void setCanChangeValue(boolean canChangeValue) {
        this.canChangeValue = canChangeValue;
        super.setCanChangeValue(canChangeValue);
    }

    @Override
    public void setTextShadow(boolean textShadow) {
        this.textShadow = textShadow;
        super.setTextShadow(textShadow);
    }

    /** Where vanilla draws the hint: an empty field that is not being typed in, at the borderless text position. */
    private void extractHint(GuiGraphicsExtractor graphics) {
        if (hint != null && isVisible() && getValue().isEmpty() && !(isFocused() && canChangeValue)) {
            graphics.text(font, hint, getX(), getY(), 0xFFFFFFFF, textShadow);
        }
    }

    @Override
    public void extractWidgetRenderState(GuiGraphicsExtractor graphics) {
        if (scale == 1.0F) {
            super.extractWidgetRenderState(graphics);
            extractHint(graphics);
            return;
        }
        // The hint and the text may be wider than the box at a large scale: keep them inside it.
        graphics.enableScissor(getX(), getY() - 1, getX() + screenWidth, getY() + screenHeight + 1);
        graphics.pose().pushMatrix();
        graphics.pose().translate(getX(), getY());
        graphics.pose().scale(scale, scale);
        graphics.pose().translate(-getX(), -getY());
        super.extractWidgetRenderState(graphics);
        extractHint(graphics);
        graphics.pose().popMatrix();
        graphics.disableScissor();
    }

    @Override
    public boolean isMouseOver(double mouseX, double mouseY) {
        return scale == 1.0F ? super.isMouseOver(mouseX, mouseY) : super.isMouseOver(unscaleX(mouseX), unscaleY(mouseY));
    }

    @Override
    public void onClick(MouseButtonEvent event, boolean doubleClick) {
        super.onClick(unscale(event), doubleClick);
    }

    @Override
    protected void onDrag(MouseButtonEvent event, double dx, double dy) {
        super.onDrag(unscale(event), dx / scale, dy / scale);
    }
}
