package com.daqem.questlines.client.gui.toast;

import com.daqem.questlines.client.gui.GuiUtil;
import com.daqem.questlines.network.ClientboundNotifyPacket;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import com.daqem.questlines.client.gui.Theme;
import com.daqem.questlines.client.gui.theme.ThemeColor;
import com.daqem.questlines.client.gui.theme.ThemeDefinition;
import com.daqem.questlines.client.gui.theme.ThemeManager;
import com.daqem.questlines.client.gui.theme.ThemeSprite;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.ARGB;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Toast for completed and newly unlocked quests. Notifications of the same kind that arrive while a toast is showing
 * are merged into it and cycled, so finishing several quests at once does not flood the screen.
 */
public class QuestToast implements Toast {

    private static final long DISPLAY_TIME = 5000L;
    private static final long ENTRY_TIME = 2500L;
    /** Minimum time between sounds for notifications merged into a toast that is already on screen. */
    private static final long MERGE_SOUND_COOLDOWN = 1000L;
    private static final Map<ClientboundNotifyPacket.Kind, Long> LAST_MERGE_SOUND = new EnumMap<>(ClientboundNotifyPacket.Kind.class);

    private final ClientboundNotifyPacket.Kind kind;
    private final List<Entry> entries = new ArrayList<>();
    private Toast.Visibility wantedVisibility = Toast.Visibility.HIDE;
    private boolean changed;
    private long lastChanged;
    private int index;
    /** Set once the toast manager has started showing this toast (it only updates visible toasts). */
    private boolean onScreen;

    private QuestToast(ClientboundNotifyPacket.Kind kind) {
        this.kind = kind;
    }

    public static void show(ToastManager manager, ClientboundNotifyPacket.Kind kind, Component title,
                            Optional<ItemStackTemplate> icon, Optional<Component> header) {
        QuestToast toast = manager.getToast(QuestToast.class, kind);
        if (toast == null) {
            toast = new QuestToast(kind);
            manager.addToast(toast);
        } else if (toast.onScreen) {
            // The first sound is played by the toast manager; merged entries would otherwise be silent.
            long now = Util.getMillis();
            Long last = LAST_MERGE_SOUND.get(kind);
            if (last == null || now - last >= MERGE_SOUND_COOLDOWN) {
                LAST_MERGE_SOUND.put(kind, now);
                Holder<SoundEvent> sound = kind == ClientboundNotifyPacket.Kind.COMPLETED ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.UI_TOAST_IN;
                manager.getMinecraft().getSoundManager().play(SimpleSoundInstance.forUI(sound, 1.0F, 1.0F));
            }
        }
        toast.entries.add(new Entry(title, GuiUtil.icon(icon), header.orElse(null)));
        toast.changed = true;
    }

    @Override
    public Object getToken() {
        return kind;
    }

    @Override
    public Toast.Visibility getWantedVisibility() {
        return wantedVisibility;
    }

    @Override
    public void update(ToastManager manager, long fullyVisibleForMs) {
        onScreen = true;
        if (changed) {
            lastChanged = fullyVisibleForMs;
            changed = false;
        }
        double multiplier = manager.getNotificationDisplayTimeMultiplier();
        long shownFor = fullyVisibleForMs - lastChanged;
        // Every merged entry gets some screen time before the toast leaves.
        double total = Math.max(DISPLAY_TIME, ENTRY_TIME * entries.size()) * multiplier;
        wantedVisibility = entries.isEmpty() || shownFor >= total ? Toast.Visibility.HIDE : Toast.Visibility.SHOW;
        if (!entries.isEmpty()) {
            index = (int) (fullyVisibleForMs / Math.max(1.0, ENTRY_TIME * multiplier)) % entries.size();
        }
    }

    @Override
    public @Nullable Holder<SoundEvent> getSoundEvent() {
        return kind == ClientboundNotifyPacket.Kind.COMPLETED ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : null;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, Font font, long fullyVisibleForMs) {
        if (entries.isEmpty()) {
            return;
        }
        ThemeDefinition previous = Theme.enter(ThemeManager.forBook());
        try {
            renderToast(graphics, font, fullyVisibleForMs);
        } finally {
            Theme.restore(previous);
        }
    }

    private void renderToast(GuiGraphicsExtractor graphics, Font font, long fullyVisibleForMs) {
        Entry entry = entries.get(Math.min(index, entries.size() - 1));
        boolean darkToast = kind == ClientboundNotifyPacket.Kind.COMPLETED || kind == ClientboundNotifyPacket.Kind.CUSTOM;
        graphics.blitSprite(GuiPipeline.TEXTURED, Theme.sprite(darkToast ? ThemeSprite.TOAST_COMPLETED : ThemeSprite.TOAST_UNLOCKED), 0, 0, width(), height());

        Component header = entry.header != null
                ? entry.header
                : Component.translatable(kind == ClientboundNotifyPacket.Kind.COMPLETED ? "questlines.toast.completed"
                        : kind == ClientboundNotifyPacket.Kind.CUSTOM ? "questlines.toast.custom"
                        : "questlines.toast.unlocked");
        if (entries.size() > 1) {
            header = Component.empty().append(header).append(" (" + (index + 1) + "/" + entries.size() + ")");
        }
        int headerColor = Theme.color(darkToast ? ThemeColor.TOAST_COMPLETED_HEADER : ThemeColor.TOAST_UNLOCKED_HEADER);
        int titleColor = Theme.color(darkToast ? ThemeColor.TOAST_COMPLETED_TITLE : ThemeColor.TOAST_UNLOCKED_TITLE);
        List<FormattedCharSequence> lines = font.split(entry.title, 125);
        if (lines.size() <= 1) {
            graphics.text(font, header, 30, 7, headerColor, false);
            graphics.text(font, lines.isEmpty() ? FormattedCharSequence.EMPTY : lines.getFirst(), 30, 18, titleColor, false);
        } else if (fullyVisibleForMs % 3000 < 1500) {
            int alpha = Mth.floor(Math.clamp((1500 - fullyVisibleForMs % 3000) / 300.0F, 0.0F, 1.0F) * 255.0F);
            graphics.text(font, header, 30, 11, ARGB.color(Math.max(alpha, 4), headerColor), false);
        } else {
            int alpha = Mth.floor(Math.clamp((fullyVisibleForMs % 3000 - 1500) / 300.0F, 0.0F, 1.0F) * 252.0F);
            int y = height() / 2 - Math.min(2, lines.size()) * 9 / 2;
            for (int i = 0; i < Math.min(2, lines.size()); i++) {
                graphics.text(font, lines.get(i), 30, y, ARGB.color(Math.max(alpha, 4), titleColor), false);
                y += 9;
            }
        }
        graphics.fakeItem(entry.icon, 8, 8);
    }

    private record Entry(Component title, ItemStack icon, @Nullable Component header) {
    }
}
