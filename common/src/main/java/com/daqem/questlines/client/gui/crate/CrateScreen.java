package com.daqem.questlines.client.gui.crate;

import com.daqem.questlines.client.gui.GuiUtil;
import com.daqem.questlines.client.gui.Theme;
import com.daqem.questlines.client.gui.book.BookPanelScreen;
import com.daqem.questlines.client.gui.book.BookUi;
import com.daqem.questlines.client.gui.theme.ThemeColor;
import com.daqem.questlines.client.gui.theme.ThemeSprite;
import com.daqem.questlines.network.view.RewardView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Reward Crate opening screen: a reel of the table's rewards that slows down and stops on what the crate rolled. The
 * server has already granted the reward, so closing early skips only the animation. Enter skips the spin as well, and
 * the narrator reads the reward the reel stops on.
 */
public class CrateScreen extends BookPanelScreen {

    private static final int WIDTH = 240;
    private static final int HEIGHT = 112;
    private static final int SLOT = 22;
    /** Slots before the rolled one, so the reel spins a few times round. */
    private static final int TARGET = 36;
    private static final int LENGTH = TARGET + 4;
    private static final long SPIN_MILLIS = 2600;

    private final Component tableTitle;
    private final List<RewardView.Option> options;
    private final int rolled;
    private final List<Integer> strip = new ArrayList<>();
    private long started = -1;
    private boolean announced;

    public CrateScreen(Component tableTitle, List<RewardView.Option> options, int rolled) {
        super(Component.translatable("questlines.crate.title"), WIDTH, HEIGHT);
        this.tableTitle = tableTitle;
        this.options = List.copyOf(options);
        this.rolled = Math.clamp(rolled, 0, Math.max(0, options.size() - 1));
        Random random = new Random();
        for (int i = 0; i < LENGTH; i++) {
            strip.add(i == TARGET ? this.rolled : random.nextInt(Math.max(1, options.size())));
        }
    }

    public static void open(Component tableTitle, List<RewardView.Option> options, int rolled) {
        if (options.isEmpty()) {
            return;
        }
        Minecraft.getInstance().gui.setScreen(new CrateScreen(tableTitle, options, rolled));
    }

    /** The reward the reel stops on, for tests. */
    public RewardView.Option rolledOption() {
        return options.get(rolled);
    }

    public boolean finished() {
        return started >= 0 && Util.getMillis() - started >= SPIN_MILLIS;
    }

    @Override
    public String pageName() {
        return "crate";
    }

    @Override
    protected void init() {
        super.init();
        if (started < 0) {
            started = Util.getMillis();
        }
    }

    @Override
    protected Component heading() {
        return Component.translatable("questlines.crate.opening", tableTitle);
    }

    @Override
    protected void renderPage(GuiGraphicsExtractor graphics) {
        float progress = Math.clamp((Util.getMillis() - started) / (float) SPIN_MILLIS, 0F, 1F);
        float eased = 1F - (float) Math.pow(1F - progress, 3);
        renderReel(graphics, eased * TARGET * SLOT, progress >= 1F);

        int y = top + border + TITLE_HEIGHT + 4 + SLOT + 16;
        if (progress >= 1F) {
            RewardView.Option option = options.get(rolled);
            Component got = Component.translatable("questlines.crate.received", option.text());
            if (!announced) {
                announced = true;
                narrate(got);
            }
            centered(graphics, GuiUtil.ellipsize(font, got, WIDTH - border * 2 - 12), left + WIDTH / 2, y, Theme.color(ThemeColor.TEXT_DARK));
            Component done = Component.translatable("questlines.crate.done");
            int buttonWidth = font.width(done) + 16;
            ui.button(graphics, left + (WIDTH - buttonWidth) / 2, y + 14, buttonWidth, 14, done, BookUi.Style.GOLD, true, this::onClose);
        } else {
            centered(graphics, Component.translatable("questlines.crate.rolling").getVisualOrderText(), left + WIDTH / 2, y, Theme.color(ThemeColor.TEXT_MUTED));
        }
    }

    /** Text centered on {@code cx}, without the drop shadow that {@code centeredText} adds: the panel is paper. */
    private void centered(GuiGraphicsExtractor graphics, FormattedCharSequence text, int cx, int y, int color) {
        graphics.text(font, text, cx - font.width(text) / 2, y, color, false);
    }

    private void renderReel(GuiGraphicsExtractor graphics, float offset, boolean done) {
        int x0 = left + border + 8;
        int x1 = left + WIDTH - border - 8;
        int y0 = top + border + TITLE_HEIGHT + 8;
        int centre = (x0 + x1) / 2;
        graphics.blitSprite(GuiPipeline.TEXTURED, Theme.sprite(ThemeSprite.INSET), x0, y0 - 3, x1 - x0, SLOT + 6);
        graphics.enableScissor(x0 + 2, y0 - 2, x1 - 2, y0 + SLOT + 2);
        for (int i = 0; i < strip.size(); i++) {
            int x = Math.round(centre - SLOT / 2F + i * SLOT - offset);
            if (x + SLOT < x0 || x > x1) {
                continue;
            }
            boolean winner = done && i == TARGET;
            graphics.fill(x + 1, y0, x + SLOT - 1, y0 + SLOT, Theme.color(winner ? ThemeColor.GOLD : ThemeColor.PAPER_LINE));
            graphics.fill(x + 2, y0 + 1, x + SLOT - 2, y0 + SLOT - 1, Theme.color(winner ? ThemeColor.SLOT_HIGHLIGHT : ThemeColor.SLOT));
            RewardView.Option option = options.get(strip.get(i));
            ItemStack icon = GuiUtil.icon(option.icon());
            if (!icon.isEmpty()) {
                graphics.fakeItem(icon, x + 3, y0 + 3);
                if (option.count() > 1) {
                    graphics.itemDecorations(font, icon, x + 3, y0 + 3, String.valueOf(option.count()));
                }
            }
        }
        graphics.disableScissor();
        // The marker the reel stops under.
        graphics.fill(centre - 1, y0 - 4, centre + 1, y0 - 1, Theme.color(ThemeColor.GOLD_DARK));
        graphics.fill(centre - 1, y0 + SLOT + 1, centre + 1, y0 + SLOT + 4, Theme.color(ThemeColor.GOLD_DARK));
    }

    /** Enter while the reel spins skips to the result. */
    @Override
    protected boolean activateWithoutFocus() {
        if (finished()) {
            return false;
        }
        started = Util.getMillis() - SPIN_MILLIS;
        return true;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }
        if (event.isLeftMouse() && !finished()) {
            // Clicking while it spins skips to the result.
            started = Util.getMillis() - SPIN_MILLIS;
            return true;
        }
        return false;
    }
}
