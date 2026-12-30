package com.daqem.questlines.client.gui.party;

import com.daqem.knot.Knot;
import com.daqem.questlines.client.gui.GuiUtil;
import com.daqem.questlines.client.gui.QuestlinesScreens;
import com.daqem.questlines.client.gui.Theme;
import com.daqem.questlines.client.gui.book.BookPanelScreen;
import com.daqem.questlines.client.gui.book.BookUi;
import com.daqem.questlines.client.gui.theme.ThemeColor;
import com.daqem.questlines.network.ServerboundPartyPacket;
import com.daqem.questlines.network.view.PartyView;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * The quest book's party page: members, invites, joining and leaving on top of {@code /questlines party}. An invite
 * shows what joining changes for the player's team quests under the server's merge policy before they confirm, and
 * the leave button lists what leaving changes. Tab and the arrow keys reach every button, Page Up and Page Down scroll,
 * and the narrator reads whom a button acts on; members show online or offline by shape as well as color.
 */
public class PartyScreen extends BookPanelScreen {

    private static final int WIDTH = 300;
    private static final int HEIGHT = 230;
    private static final int PAD = 8;
    /** Preview rows shown before "and N more". */
    private static final int PREVIEW_ROWS = 6;

    private static @Nullable PartyView latest;

    private double scroll;
    private int contentHeight;

    public PartyScreen() {
        super(Component.translatable("questlines.party.title"), WIDTH, HEIGHT);
    }

    /** Opens the party page and asks the server for its contents. */
    public static void open() {
        latest = null;
        Minecraft.getInstance().gui.setScreen(new PartyScreen());
        Knot.NETWORKING.sendToServer(new ServerboundPartyPacket(ServerboundPartyPacket.Action.REFRESH));
    }

    /** Handles the server's answer; {@code open} opens the page if it is not open yet. */
    public static void receive(PartyView view, boolean open) {
        latest = view;
        Minecraft minecraft = Minecraft.getInstance();
        if (open && !(minecraft.gui.screen() instanceof PartyScreen)) {
            minecraft.gui.setScreen(new PartyScreen());
        }
    }

    /** The last contents the server sent, for tests and the book. */
    public static @Nullable PartyView latest() {
        return latest;
    }

    private static void send(ServerboundPartyPacket.Action action, @Nullable UUID target) {
        Knot.NETWORKING.sendToServer(new ServerboundPartyPacket(action, Optional.ofNullable(target)));
    }

    @Override
    public String pageName() {
        return "party";
    }

    @Override
    protected void renderPage(GuiGraphicsExtractor graphics) {
        int x0 = left + border + PAD;
        int x1 = left + WIDTH - border - PAD;
        int y0 = top + border + TITLE_HEIGHT + 4;
        int y1 = top + HEIGHT - border - 4;
        graphics.enableScissor(x0 - 2, y0, x1 + 2, y1);
        ui.clip(x0 - 2, y0, x1 + 2, y1);
        int end = renderContent(graphics, x0, (int) (y0 - scroll), x1 - x0);
        contentHeight = end + (int) scroll - y0;
        ui.unclip();
        graphics.disableScissor();
    }

    private int renderContent(GuiGraphicsExtractor graphics, int x, int y, int width) {
        PartyView view = latest;
        if (view == null) {
            graphics.text(font, Component.translatable("questlines.party.loading"), x, y, Theme.color(ThemeColor.TEXT_MUTED), false);
            return y + 10;
        }
        if (!view.partiesUsed()) {
            y = paragraph(graphics, Component.translatable("questlines.party.unused",
                    view.team().isEmpty() ? Component.translatable("questlines.party.no_team") : Component.literal(view.team())), x, y, width, Theme.color(ThemeColor.TEXT_MUTED));
            y += 4;
        }
        if (view.inParty()) {
            y = header(graphics, Component.translatable("questlines.party.members", view.members().size()), x, y, width);
            for (PartyView.Member member : view.members()) {
                Component name = Component.literal(member.name());
                if (member.owner()) {
                    name = Component.translatable("questlines.party.owner", name);
                }
                presence(graphics, member.online(), x, y + 2);
                graphics.text(font, GuiUtil.ellipsize(font, name, width - 8), x + 8, y,
                        Theme.color(member.online() ? ThemeColor.TEXT_DARK : ThemeColor.TEXT_MUTED), false);
                y += 10;
            }
            y += 3;
            Component leave = Component.translatable("questlines.party.leave");
            int leaveWidth = font.width(leave) + 14;
            ui.button(graphics, x, y, leaveWidth, 14, leave, Component.translatable("questlines.party.narration.leave", memberList(view)),
                    BookUi.Style.SLATE, true, () -> send(ServerboundPartyPacket.Action.LEAVE, null));
            y += 18;
            if (view.partiesUsed()) {
                y = preview(graphics, view.leavePreview(), Component.translatable("questlines.party.leave_preview"),
                        Component.translatable("questlines.party.leave_preview_none"), x, y, width);
            }

            y = header(graphics, Component.translatable("questlines.party.invite_header"), x, y, width);
            if (view.invitable().isEmpty()) {
                y = paragraph(graphics, Component.translatable("questlines.party.invite_none"), x, y, width, Theme.color(ThemeColor.TEXT_MUTED));
            }
            Component invite = Component.translatable("questlines.party.invite");
            int inviteWidth = font.width(invite) + 12;
            for (PartyView.Member candidate : view.invitable()) {
                graphics.text(font, GuiUtil.ellipsize(font, Component.literal(candidate.name()), width - inviteWidth - 6), x, y + 3, Theme.color(ThemeColor.TEXT_DARK), false);
                ui.button(graphics, x + width - inviteWidth, y, inviteWidth, 13, invite,
                        Component.translatable("questlines.party.narration.invite", candidate.name()), BookUi.Style.SLATE, true,
                        () -> send(ServerboundPartyPacket.Action.INVITE, candidate.id()));
                y += 15;
            }
        } else {
            // The invite comes first, with Join and Decline right under its header, then what joining changes.
            if (view.invite().isPresent()) {
                PartyView.Invite invite = view.invite().get();
                y = header(graphics, Component.translatable("questlines.party.invited", invite.owner(), invite.size()), x, y, width);
                Component join = Component.translatable("questlines.party.join");
                int joinWidth = font.width(join) + 14;
                ui.button(graphics, x, y, joinWidth, 14, join, Component.translatable("questlines.party.narration.join", invite.owner()),
                        BookUi.Style.GOLD, true, () -> send(ServerboundPartyPacket.Action.JOIN, null));
                Component decline = Component.translatable("questlines.party.decline");
                int declineWidth = font.width(decline) + 14;
                ui.button(graphics, x + joinWidth + 4, y, declineWidth, 14, decline,
                        Component.translatable("questlines.party.narration.decline", invite.owner()), BookUi.Style.SLATE, true,
                        () -> send(ServerboundPartyPacket.Action.DECLINE, null));
                y += 18;
                if (view.partiesUsed()) {
                    y = preview(graphics, invite.preview(), Component.translatable("questlines.party.join_preview"),
                            Component.translatable("questlines.party.join_preview_none"), x, y, width);
                }
                y += 4;
            }
            y = paragraph(graphics, Component.translatable("questlines.party.none"), x, y, width, Theme.color(ThemeColor.TEXT_MUTED));
            Component create = Component.translatable("questlines.party.create");
            int createWidth = font.width(create) + 14;
            ui.button(graphics, x, y + 2, createWidth, 14, create, BookUi.Style.SLATE, true,
                    () -> send(ServerboundPartyPacket.Action.CREATE, null));
            y += 20;
        }
        y += 2;
        y = paragraph(graphics, Component.translatable("questlines.party.policies",
                Component.translatable("questlines.party.join_policy." + view.joinPolicy()),
                Component.translatable("questlines.party.leave_policy." + view.leavePolicy())), x, y, width, Theme.color(ThemeColor.TEXT_MUTED));
        if (view.status().isPresent()) {
            y = paragraph(graphics, view.status().get().copy().withStyle(ChatFormatting.ITALIC), x, y + 2, width, Theme.color(ThemeColor.TEXT_DARK));
        }
        return y;
    }

    private int preview(GuiGraphicsExtractor graphics, List<PartyView.Change> changes, Component title, Component none,
                        int x, int y, int width) {
        if (changes.isEmpty()) {
            return paragraph(graphics, none, x, y, width, Theme.color(ThemeColor.TEXT_MUTED)) + 3;
        }
        y = paragraph(graphics, title, x, y, width, Theme.color(ThemeColor.TEXT_DARK));
        int shown = Math.min(changes.size(), PREVIEW_ROWS);
        for (int i = 0; i < shown; i++) {
            PartyView.Change change = changes.get(i);
            Component row = Component.translatable("questlines.party.change", change.quest(),
                    change.before().copy().withStyle(ChatFormatting.GRAY),
                    change.after().copy().withStyle(ChatFormatting.DARK_GREEN));
            graphics.text(font, GuiUtil.ellipsize(font, row, width - 6), x + 6, y, Theme.color(ThemeColor.TEXT_DARK), false);
            y += 10;
        }
        if (changes.size() > shown) {
            graphics.text(font, Component.translatable("questlines.hud.more", changes.size() - shown), x + 6, y, Theme.color(ThemeColor.TEXT_MUTED), false);
            y += 10;
        }
        return y + 3;
    }

    /** Online is a filled square, offline a hollow one, so it does not rely on color. */
    private static void presence(GuiGraphicsExtractor graphics, boolean online, int x, int y) {
        if (online) {
            graphics.fill(x, y, x + 5, y + 5, Theme.color(ThemeColor.ONLINE));
            return;
        }
        int color = Theme.color(ThemeColor.OFFLINE);
        graphics.fill(x, y, x + 5, y + 1, color);
        graphics.fill(x, y + 4, x + 5, y + 5, color);
        graphics.fill(x, y + 1, x + 1, y + 4, color);
        graphics.fill(x + 4, y + 1, x + 5, y + 4, color);
    }

    /** The members for the narrator: name, leader and online or offline. */
    private static Component memberList(PartyView view) {
        List<Component> names = new ArrayList<>();
        for (PartyView.Member member : view.members()) {
            Component name = Component.literal(member.name());
            if (member.owner()) {
                name = Component.translatable("questlines.party.owner", name);
            }
            names.add(Component.translatable("questlines.party.narration.member", name,
                    Component.translatable(member.online() ? "questlines.party.online" : "questlines.party.offline")));
        }
        return CommonComponents.joinForNarration(names.toArray(Component[]::new));
    }

    private int header(GuiGraphicsExtractor graphics, Component text, int x, int y, int width) {
        y += 3;
        Component bold = text.copy().withStyle(ChatFormatting.BOLD);
        graphics.text(font, bold, x, y, Theme.color(ThemeColor.TEXT_DARK), false);
        graphics.fill(x + font.width(bold) + 4, y + 4, x + width, y + 5, Theme.color(ThemeColor.PAPER_LINE));
        return y + 13;
    }

    private int paragraph(GuiGraphicsExtractor graphics, Component text, int x, int y, int width, int color) {
        for (FormattedCharSequence line : font.split(text, width)) {
            graphics.text(font, line, x, y, color, false);
            y += 10;
        }
        return y;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scrollBy(-scrollY * 12);
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_PAGEDOWN || event.key() == InputConstants.KEY_PAGEUP) {
            int page = HEIGHT - border * 2 - 24 - 20;
            scrollBy(event.key() == InputConstants.KEY_PAGEDOWN ? page : -page);
            return true;
        }
        return super.keyPressed(event);
    }

    private void scrollBy(double amount) {
        int view = HEIGHT - border * 2 - 24;
        scroll = Math.clamp(scroll + amount, 0, Math.max(0, contentHeight - view));
    }

    @Override
    public void onClose() {
        QuestlinesScreens.openBook(null);
    }

}
