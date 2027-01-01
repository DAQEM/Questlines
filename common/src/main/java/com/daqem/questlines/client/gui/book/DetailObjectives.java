package com.daqem.questlines.client.gui.book;

import com.daqem.knot.Knot;
import com.daqem.questlines.book.objective.DisplayNames;
import com.daqem.questlines.book.objective.ObjectiveKind;
import com.daqem.questlines.client.data.ClientAdminView;
import com.daqem.questlines.client.data.ClientQuestData;
import com.daqem.questlines.client.gui.GuiUtil;
import com.daqem.questlines.client.gui.Theme;
import com.daqem.questlines.client.gui.theme.ThemeColor;
import com.daqem.questlines.client.gui.theme.ThemeSprite;
import com.daqem.questlines.network.ServerboundSubmitPacket;
import com.daqem.questlines.network.view.ContributorView;
import com.daqem.questlines.network.view.ObjectiveView;
import com.daqem.questlines.network.view.QuestProgressView;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.network.view.WaypointView;
import com.daqem.questlines.progress.QuestState;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * The work part of the quest detail panel: the objectives with their progress bars and submit buttons, the locations
 * they take place at, and the contributor leaderboard of team and server quests.
 */
final class DetailObjectives {

    private static final int ICON = DetailColumn.ICON;

    private final BookUi ui;
    private final DetailColumn column;
    private final Consumer<Component> onTooltip;
    private final IntConsumer onHoverCycleSize;
    /** Coordinates last copied to the clipboard, and when, so their button can say "Copied" for a moment. */
    private @Nullable String copied;
    private long copiedAt;

    /**
     * @param onTooltip        receives the text tooltip of a hovered copy button
     * @param onHoverCycleSize receives how many icons a hovered objective slot cycles through
     */
    DetailObjectives(BookUi ui, DetailColumn column, Consumer<Component> onTooltip, IntConsumer onHoverCycleSize) {
        this.ui = ui;
        this.column = column;
        this.onTooltip = onTooltip;
        this.onHoverCycleSize = onHoverCycleSize;
    }

    int render(QuestDetailPanel.Frame f, int y) {
        QuestView quest = f.quest();
        if (!quest.objectives().isEmpty()) {
            y = column.header(f.graphics(), Component.translatable("questlines.screen.objectives"), f.left(), y, f.width());
            List<ObjectiveView> objectives = quest.objectives();
            for (int i = 0; i < objectives.size(); i++) {
                y = renderObjective(f, objectives.get(i), ClientQuestData.isObjectiveUnlocked(quest, i), y);
            }
        }
        if (!quest.waypoints().isEmpty()) {
            y = renderWaypoints(f, quest.waypoints(), y);
        }
        QuestProgressView shared = ClientQuestData.progress(quest.id());
        if (quest.scope().isShared() && shared != null && !shared.leaderboard().isEmpty()) {
            y = renderLeaderboard(f, shared.leaderboard(), y);
        }
        return y;
    }

    /** One objective: its icon, text, progress bar with count, and a check or submit button for manual objectives. */
    private int renderObjective(QuestDetailPanel.Frame f, ObjectiveView objective, boolean unlocked, int y) {
        GuiGraphicsExtractor graphics = f.graphics();
        QuestState state = f.state();
        int left = f.left();
        int count = Math.min(objective.count(), ClientQuestData.count(f.quest().id(), objective.id()));
        boolean done = count >= objective.count() || state.isDone();
        if (state.isDone()) {
            count = objective.count();
        }

        ItemStack icon = GuiUtil.cycling(objective.icons(), objective.icon());
        if (column.iconSlot(graphics, icon, left, y, null)) {
            onHoverCycleSize.accept(objective.icons().size());
        }
        if (done) {
            // Done objectives get a check mark, not only a green bar.
            BookUi.badge(graphics, ThemeSprite.BADGE_CHECK, left + ICON - 7, y + ICON - 7, 8);
        }

        Component text = objective.text().copy();
        if (objective.optional()) {
            text = Component.empty().append(text).append(Component.literal(" ")).append(
                    Component.translatable("questlines.screen.optional_suffix").withStyle(ChatFormatting.ITALIC));
        }
        int textColor = done ? Theme.color(ThemeColor.OBJECTIVE_DONE)
                : (!unlocked || objective.optional()) ? Theme.color(ThemeColor.TEXT_MUTED) : Theme.color(ThemeColor.TEXT_DARK);
        int ty = column.lines(graphics, text, left + ICON + 2, y, f.width() - ICON - 2, textColor);

        boolean manual = unlocked && objective.kind().isManual() && state == QuestState.ACTIVE && !done && !ClientAdminView.active();
        int barY = ty + 1;
        renderProgressRow(f, objective, count, done, manual, barY);
        return Math.max(y + ICON, barY + ui.lineHeight() - 1) + 4;
    }

    /** The progress bar and "count/total" under an objective's text, with the manual objective's button at the end. */
    private void renderProgressRow(QuestDetailPanel.Frame f, ObjectiveView objective, int count, boolean done, boolean manual, int barY) {
        GuiGraphicsExtractor graphics = f.graphics();
        int textLeft = f.left() + ICON + 2;
        int textWidth = f.width() - ICON - 2;
        Component countText = objective.progress(count);
        int countWidth = ui.width(countText);
        int buttonWidth = manual ? 40 : 0;
        int barWidth = textWidth - countWidth - 4 - (manual ? buttonWidth + 4 : 0);
        GuiUtil.progressBar(graphics, textLeft, barY + 2, Math.max(10, barWidth), 4, (float) count / Math.max(1, objective.count()),
                Theme.color(ThemeColor.BAR_BACKGROUND), done ? Theme.color(ThemeColor.BAR_DONE) : Theme.color(ThemeColor.BAR_FILL));
        ui.text(graphics, countText.getVisualOrderText(), textLeft + Math.max(10, barWidth) + 4, barY,
                done ? Theme.color(ThemeColor.OBJECTIVE_DONE) : Theme.color(ThemeColor.TEXT_MUTED));
        if (manual) {
            boolean checkmark = objective.kind() == ObjectiveKind.CHECKMARK;
            Component label = Component.translatable(checkmark ? "questlines.screen.check" : "questlines.screen.submit");
            Identifier questId = f.quest().id();
            ui.button(graphics, f.left() + f.width() - buttonWidth, barY - 3, buttonWidth, 13, label, BookUi.Style.SLATE, true,
                    () -> Knot.NETWORKING.sendToServer(new ServerboundSubmitPacket(questId, objective.id())));
        }
    }

    /** Waypoint rows: name, coordinates with dimension and distance, and a button that copies the coordinates. */
    private int renderWaypoints(QuestDetailPanel.Frame f, List<WaypointView> waypoints, int y) {
        y = column.header(f.graphics(), Component.translatable("questlines.screen.location"), f.left(), y, f.width());
        for (WaypointView waypoint : waypoints) {
            y = renderWaypoint(f, waypoint, y);
        }
        return y + 1;
    }

    private int renderWaypoint(QuestDetailPanel.Frame f, WaypointView waypoint, int y) {
        GuiGraphicsExtractor graphics = f.graphics();
        int left = f.left();
        int width = f.width();
        Component copyLabel = Component.translatable(copied != null && copied.equals(waypoint.coordinates())
                && Util.getMillis() - copiedAt < 1500 ? "questlines.screen.copied" : "questlines.screen.copy");
        int buttonWidth = Math.max(32, ui.font.width(copyLabel) + 8);
        int textWidth = width - buttonWidth - 4;
        int rowTop = y;
        if (waypoint.name().isPresent()) {
            graphics.text(ui.font, GuiUtil.ellipsize(ui.font, waypoint.name().get(), textWidth), left, y, Theme.color(ThemeColor.TEXT_DARK), false);
            y += 10;
        }
        graphics.text(ui.font, GuiUtil.ellipsize(ui.font, Component.literal(waypoint.coordinates()), textWidth), left, y, Theme.color(ThemeColor.TEXT_DARK), false);
        y += 10;
        Component detail = waypointDetail(waypoint, ui.minecraft.player);
        if (detail != null) {
            graphics.text(ui.font, GuiUtil.ellipsize(ui.font, detail, textWidth), left, y, Theme.color(ThemeColor.TEXT_MUTED), false);
            y += 10;
        }
        int buttonX = left + width - buttonWidth;
        int buttonY = rowTop + Math.max(0, (y - rowTop - 13) / 2);
        ui.button(graphics, buttonX, buttonY, buttonWidth, 13, copyLabel, BookUi.Style.SLATE, true, () -> {
            ui.minecraft.keyboardHandler.setClipboard(waypoint.coordinates());
            copied = waypoint.coordinates();
            copiedAt = Util.getMillis();
        });
        if (ui.hovered(buttonX, buttonY, left + width, buttonY + 13)) {
            onTooltip.accept(Component.translatable("questlines.screen.copy_tooltip", waypoint.coordinates()));
        }
        return Math.max(y, buttonY + 13) + 3;
    }

    /** "Overworld, 45 blocks away", "In the Nether" when the player is elsewhere, or null with nothing to say. */
    private static @Nullable Component waypointDetail(WaypointView waypoint, @Nullable LocalPlayer player) {
        Component dimensionName = waypoint.dimension().map(DisplayNames::dimension).orElse(null);
        if (player == null) {
            return dimensionName;
        }
        boolean sameDimension = waypoint.dimension().isEmpty()
                || waypoint.dimension().get().equals(player.level().dimension().identifier());
        if (!sameDimension) {
            return Component.translatable("questlines.screen.location_other_dimension", dimensionName);
        }
        int distance = waypoint.distanceTo(player.getX(), player.getY(), player.getZ());
        return dimensionName == null
                ? Component.translatable("questlines.screen.location_distance", distance)
                : Component.translatable("questlines.screen.location_distance_in", dimensionName, distance);
    }

    /** Top contributors of a team or server quest this round, with the player's own row highlighted. */
    private int renderLeaderboard(QuestDetailPanel.Frame f, List<ContributorView> rows, int y) {
        GuiGraphicsExtractor graphics = f.graphics();
        int left = f.left();
        int width = f.width();
        y = column.header(graphics, Component.translatable("questlines.screen.leaderboard"), left, y, width);
        int previous = 0;
        for (ContributorView row : rows) {
            if (row.rank() > previous + 1) {
                ui.text(graphics, "⋮", left + 4, y, Theme.color(ThemeColor.TEXT_MUTED));
                y += ui.lineHeight();
            }
            previous = row.rank();
            // The player's own row is bold as well as green, so it does not rely on color.
            int color = Theme.color(row.self() ? ThemeColor.TEXT_SUCCESS : ThemeColor.TEXT_DARK);
            String rank = row.rank() + ".";
            int rankWidth = ui.width("00.");
            ui.text(graphics, rank, left, y, Theme.color(ThemeColor.TEXT_MUTED));
            String amount = String.valueOf(row.amount());
            int amountWidth = ui.width(amount);
            Component name = Component.literal(row.name()).withStyle(row.self() ? ChatFormatting.BOLD : ChatFormatting.RESET);
            ui.text(graphics, ui.ellipsize(name, width - rankWidth - amountWidth - 4), left + rankWidth, y, color);
            ui.text(graphics, amount, left + width - amountWidth, y, color);
            y += ui.lineHeight();
        }
        return y + 3;
    }
}
