package com.daqem.questlines.client.gui.book;

import com.daqem.knot.Knot;
import com.daqem.questlines.client.data.ClientAdminView;
import com.daqem.questlines.client.data.ClientQuestData;
import com.daqem.questlines.client.gui.GuiUtil;
import com.daqem.questlines.client.gui.Theme;
import com.daqem.questlines.client.gui.theme.ThemeColor;
import com.daqem.questlines.network.ClientboundAdminViewPacket;
import com.daqem.questlines.network.ServerboundAdminPacket;
import com.daqem.questlines.network.ServerboundClaimInboxPacket;
import com.daqem.questlines.network.ServerboundClaimPacket;
import com.daqem.questlines.network.view.QuestlineView;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The title band at the top of the frame: the book title and the open questline on the left; Claim all and the reward
 * inbox on the right. In an admin view it names the viewed player and their team instead, with Lock all, Freeze
 * rewards and Exit buttons.
 */
final class BookHeader {

    private static final int BUTTON_HEIGHT = 14;
    private static final int PADDING = 2;

    private final BookUi ui;
    private final BookFrame frame;
    private final Runnable close;
    /** Tooltip of the hovered header control this frame. */
    private @Nullable List<Component> tooltip;

    /** @param close leaves the book, which ends an admin view */
    BookHeader(BookUi ui, BookFrame frame, Runnable close) {
        this.ui = ui;
        this.frame = frame;
        this.close = close;
    }

    /**
     * Draws the band's title and buttons; returns the tooltip of the hovered button or admin title, or null.
     *
     * @param bookTitle the title used when the pack gives the book none
     * @param line      the questline the canvas shows, or null
     */
    @Nullable List<Component> render(GuiGraphicsExtractor graphics, Component bookTitle, @Nullable QuestlineView line) {
        // The header band runs from the inner edge of the frame down to the sidebar and canvas.
        int bandTop = frame.top + frame.border;
        int bandCenter = bandTop + frame.header / 2;
        int buttonY = bandCenter - BUTTON_HEIGHT / 2;
        int buttonsX1 = frame.right - frame.border - PADDING;
        tooltip = null;

        int buttonsWidth = 0;
        int claimable = ClientQuestData.claimableWithoutChoice();
        ClientboundAdminViewPacket.State admin = ClientAdminView.state();
        if (admin != null) {
            buttonsWidth = renderAdminButtons(graphics, admin, buttonsX1, buttonY);
            claimable = 0;
        }
        if (claimable > 0) {
            Component label = Component.translatable("questlines.screen.claim_all", claimable);
            int w = ui.font.width(label) + 14;
            ui.button(graphics, buttonsX1 - w, buttonY, w, BUTTON_HEIGHT, label,
                    BookUi.Style.GOLD, true, () -> Knot.NETWORKING.sendToServer(new ServerboundClaimPacket(Optional.empty())));
            buttonsWidth += w + 4;
        }
        List<ItemStackTemplate> inbox = ClientQuestData.inbox();
        if (!inbox.isEmpty() && admin == null) {
            buttonsWidth += renderInboxButton(graphics, inbox, buttonsX1 - buttonsWidth, buttonY) + 4;
        }

        // Dark text on the light slate band; the glyphs are 7 px tall, so center on that rather than the 9 px line.
        int headerText = Theme.color(ThemeColor.HEADER_TEXT);
        MutableComponent title = ClientQuestData.bookTitle().orElse(bookTitle).copy().withColor(headerText & 0xFFFFFF);
        if (admin != null) {
            title = adminTitle(admin, bandTop).append(Component.literal("  ").append(title));
        }
        if (line != null) {
            title.append(Component.literal("  ›  ").withColor(headerText & 0xFFFFFF))
                    .append(line.title().copy().withStyle(ChatFormatting.BOLD).withColor(Theme.color(ThemeColor.HEADER_TITLE) & 0xFFFFFF));
        }
        int maxTitle = frame.right - frame.left - (frame.border + PADDING) * 2 - buttonsWidth - 6;
        graphics.text(ui.font, GuiUtil.ellipsize(ui.font, title, maxTitle), frame.left + frame.border + PADDING, bandCenter - 4, headerText, false);
        return tooltip;
    }

    /** The reward inbox button ending at {@code x1}, listing the first rewards when hovered; returns its width. */
    private int renderInboxButton(GuiGraphicsExtractor graphics, List<ItemStackTemplate> inbox, int x1, int y) {
        Component label = Component.translatable("questlines.screen.inbox_count", inbox.size());
        int w = ui.font.width(label) + 14;
        boolean hovered = ui.button(graphics, x1 - w, y, w, BUTTON_HEIGHT, label,
                BookUi.Style.SLATE, true, () -> Knot.NETWORKING.sendToServer(ServerboundClaimInboxPacket.INSTANCE));
        if (hovered) {
            List<Component> tip = new ArrayList<>();
            tip.add(Component.translatable("questlines.screen.inbox_tooltip").withStyle(ChatFormatting.GOLD));
            int shown = Math.min(inbox.size(), 8);
            for (int i = 0; i < shown; i++) {
                ItemStack stack = inbox.get(i).create();
                tip.add(Component.literal(stack.getCount() + "× ").append(stack.getHoverName()).withStyle(ChatFormatting.GRAY));
            }
            if (inbox.size() > shown) {
                tip.add(Component.translatable("questlines.hud.more", inbox.size() - shown).withStyle(ChatFormatting.DARK_GRAY));
            }
            tooltip = tip;
        }
        return w;
    }

    /** "Viewing <player>" and their team, which explains how the team was found when hovered. */
    private MutableComponent adminTitle(ClientboundAdminViewPacket.State admin, int bandTop) {
        MutableComponent adminTitle = Component.translatable("questlines.admin.title", admin.label()).withStyle(ChatFormatting.BOLD)
                .withColor(Theme.color(ThemeColor.ADMIN_TEXT) & 0xFFFFFF);
        Component team = adminTeamShort(admin);
        if (team != null) {
            adminTitle.append(Component.literal("  ").append(team));
        }
        List<Component> teamTip = adminTeamTooltip(admin);
        int titleX = frame.left + frame.border + PADDING;
        if (!teamTip.isEmpty() && tooltip == null && ui.mouseY >= bandTop && ui.mouseY < bandTop + frame.header
                && ui.mouseX >= titleX && ui.mouseX < titleX + ui.font.width(adminTitle)) {
            tooltip = teamTip;
        }
        return adminTitle;
    }

    /** The viewed player's team for the admin header, marked when it may not be current; null without a team. */
    private static @Nullable Component adminTeamShort(ClientboundAdminViewPacket.State admin) {
        return switch (admin.teamStatus()) {
            case NONE -> null;
            case LINKED -> Component.translatable("questlines.admin.team", adminTeamName(admin.team())).withStyle(ChatFormatting.DARK_GREEN);
            case MOVED, LAST_KNOWN -> Component.translatable("questlines.admin.team_uncertain", adminTeamName(admin.team())).withStyle(ChatFormatting.GOLD);
            case UNKNOWN -> Component.translatable("questlines.admin.team_unknown").withStyle(ChatFormatting.RED);
        };
    }

    private static Component adminTeamName(String team) {
        return team.isEmpty() ? Component.translatable("questlines.admin.no_team") : Component.literal(team);
    }

    /** Explains how an offline player's team was found, shown when hovering the admin title. */
    private static List<Component> adminTeamTooltip(ClientboundAdminViewPacket.State admin) {
        return switch (admin.teamStatus()) {
            case NONE, LINKED -> List.of();
            case MOVED -> List.of(admin.teamDetail().isEmpty()
                    ? Component.translatable("questlines.admin.team_left_tooltip", adminTeamName(admin.team()))
                    : Component.translatable("questlines.admin.team_moved_tooltip", adminTeamName(admin.team()), admin.teamDetail()));
            case LAST_KNOWN -> List.of(Component.translatable("questlines.admin.team_last_known_tooltip", adminTeamName(admin.team()), admin.teamDetail()));
            case UNKNOWN -> List.of(Component.translatable("questlines.admin.team_unknown_tooltip", admin.teamDetail()));
        };
    }

    /** Lock all, freeze rewards and exit, right aligned in the header; returns the width they take. */
    private int renderAdminButtons(GuiGraphicsExtractor graphics, ClientboundAdminViewPacket.State admin, int x1, int y) {
        int x = x1;
        Component exit = Component.translatable("questlines.admin.exit");
        int w = ui.font.width(exit) + 14;
        x -= w;
        ui.button(graphics, x, y, w, BUTTON_HEIGHT, exit, BookUi.Style.SLATE, true, close);
        Component freeze = Component.translatable(admin.rewardsFrozen() ? "questlines.admin.unfreeze_rewards" : "questlines.admin.freeze_rewards");
        w = ui.font.width(freeze) + 14;
        x -= w + 4;
        if (ui.button(graphics, x, y, w, BUTTON_HEIGHT, freeze, admin.rewardsFrozen() ? BookUi.Style.GOLD : BookUi.Style.SLATE, admin.online(),
                () -> ClientAdminView.act(ServerboundAdminPacket.Action.FREEZE_REWARDS, null))) {
            tooltip = List.of(Component.translatable(admin.online() ? "questlines.admin.freeze_tooltip" : "questlines.admin.offline_tooltip"));
        }
        Component lockAll = Component.translatable(admin.progressLocked() ? "questlines.admin.unlock_all" : "questlines.admin.lock_all");
        w = ui.font.width(lockAll) + 14;
        x -= w + 4;
        if (ui.button(graphics, x, y, w, BUTTON_HEIGHT, lockAll, admin.progressLocked() ? BookUi.Style.GOLD : BookUi.Style.SLATE, admin.online(),
                () -> ClientAdminView.act(ServerboundAdminPacket.Action.LOCK_ALL, null))) {
            tooltip = List.of(Component.translatable(admin.online() ? "questlines.admin.lock_all_tooltip" : "questlines.admin.offline_tooltip"));
        }
        return x1 - x + 4;
    }
}
