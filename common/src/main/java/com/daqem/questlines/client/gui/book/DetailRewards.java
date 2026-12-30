package com.daqem.questlines.client.gui.book;

import com.daqem.questlines.client.data.ClientQuestData;
import com.daqem.questlines.client.gui.GuiUtil;
import com.daqem.questlines.client.gui.Theme;
import com.daqem.questlines.client.gui.theme.ThemeColor;
import com.daqem.questlines.client.integration.ItemRestrictionsClientCompat;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.network.view.RewardView;
import com.daqem.questlines.progress.QuestState;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * What finishing the quest brings, at the bottom of the quest detail panel: the rewards (with the options of choice
 * rewards to pick from), the quests it unlocks and the items it unlocks. Keeps the picked options for the claim button.
 */
final class DetailRewards {

    private static final int ICON = DetailColumn.ICON;
    /** How far the options of a reward are indented under it. */
    private static final int OPTION_INDENT = 8;

    private final BookUi ui;
    private final DetailColumn column;
    private final Consumer<Identifier> openQuest;
    /** Reward index -> chosen option index for choice rewards on the currently shown quest. */
    private final Map<Integer, Integer> selectedChoices = new HashMap<>();

    DetailRewards(BookUi ui, DetailColumn column, Consumer<Identifier> openQuest) {
        this.ui = ui;
        this.column = column;
        this.openQuest = openQuest;
    }

    /** Forgets the picked options, for a newly shown quest. */
    void reset() {
        selectedChoices.clear();
    }

    /** The picked options, reward index to option index, as sent with the claim. */
    Map<Integer, Integer> choices() {
        return Map.copyOf(selectedChoices);
    }

    /** Whether every choice reward of the quest has a valid option picked. */
    boolean allChoicesPicked(QuestView quest) {
        List<RewardView> rewards = quest.rewards();
        for (int i = 0; i < rewards.size(); i++) {
            RewardView reward = rewards.get(i);
            if (reward.kind() == RewardView.Kind.CHOICE) {
                Integer picked = selectedChoices.get(i);
                if (picked == null || picked < 0 || picked >= reward.options().size()) {
                    return false;
                }
            }
        }
        return true;
    }

    int render(QuestDetailPanel.Frame f, int y) {
        QuestView quest = f.quest();
        if (!quest.rewards().isEmpty()) {
            y = renderRewards(f, y);
        }
        List<Identifier> dependents = ClientQuestData.dependentsOf(quest.id());
        if (!dependents.isEmpty()) {
            y = renderUnlocks(f, dependents, y);
        }
        List<ItemStack> unlockedItems = ItemRestrictionsClientCompat.unlockedItemsForQuest(quest.id());
        if (!unlockedItems.isEmpty()) {
            y = renderUnlockedItems(f, unlockedItems, y);
        }
        return y;
    }

    private int renderRewards(QuestDetailPanel.Frame f, int y) {
        y = column.header(f.graphics(), Component.translatable("questlines.screen.rewards"), f.left(), y, f.width());
        List<RewardView> rewards = f.quest().rewards();
        for (int i = 0; i < rewards.size(); i++) {
            y = renderReward(f, rewards.get(i), i, y);
        }
        if (f.quest().autoClaim() && !f.state().isDone()) {
            y = column.lines(f.graphics(), Component.translatable("questlines.screen.auto_claim").withStyle(ChatFormatting.ITALIC),
                    f.left(), y, f.width(), Theme.color(ThemeColor.TEXT_MUTED));
        }
        return y;
    }

    private int renderReward(QuestDetailPanel.Frame f, RewardView reward, int rewardIndex, int y) {
        GuiGraphicsExtractor graphics = f.graphics();
        column.iconSlot(graphics, GuiUtil.icon(reward.icon()), f.left(), y, countLabel(reward.count()));
        List<FormattedCharSequence> lines = ui.split(reward.text(), f.width() - ICON - 2);
        int ty = lines.size() == 1 ? y + 5 : y;
        for (FormattedCharSequence line : lines) {
            ui.text(graphics, line, f.left() + ICON + 2, ty, Theme.color(ThemeColor.TEXT_DARK));
            ty += ui.lineHeight();
        }
        y = Math.max(y + ICON, ty) + 3;
        for (int optionIndex = 0; optionIndex < reward.options().size(); optionIndex++) {
            y = renderOption(f, reward, rewardIndex, optionIndex, y);
        }
        return y;
    }

    /**
     * One option of a reward, indented under it. The options of a choice reward can be picked once the quest is
     * completed; the picked one is outlined in gold.
     */
    private int renderOption(QuestDetailPanel.Frame f, RewardView reward, int rewardIndex, int optionIndex, int rowTop) {
        GuiGraphicsExtractor graphics = f.graphics();
        int subLeft = f.left() + OPTION_INDENT;
        int subWidth = f.width() - OPTION_INDENT;
        RewardView.Option option = reward.options().get(optionIndex);
        Component label = option.text();
        if (option.chance() >= 0) {
            int pct = Math.max(1, Math.round(option.chance() * 100.0F));
            label = Component.empty().append(label).append(Component.literal(" (" + pct + "%)").withStyle(ChatFormatting.GRAY));
        }
        List<FormattedCharSequence> optLines = ui.split(label, subWidth - ICON - 5);
        int rowHeight = Math.max(ICON, optLines.size() * ui.lineHeight()) + 2;
        if (reward.kind() == RewardView.Kind.CHOICE && f.state() == QuestState.COMPLETED) {
            renderChoiceRow(graphics, label, rewardIndex, optionIndex, new int[]{subLeft - 1, rowTop - 1, subLeft + subWidth, rowTop + rowHeight - 1});
        }
        column.iconSlot(graphics, GuiUtil.icon(option.icon()), subLeft, rowTop, countLabel(option.count()));
        int oty = optLines.size() == 1 ? rowTop + 5 : rowTop + 1;
        for (FormattedCharSequence line : optLines) {
            ui.text(graphics, line, subLeft + ICON + 3, oty, Theme.color(ThemeColor.TEXT_DARK));
            oty += ui.lineHeight();
        }
        return rowTop + rowHeight + 2;
    }

    /** Makes an option row clickable to pick it, and draws its picked or hovered background in {@code box}. */
    private void renderChoiceRow(GuiGraphicsExtractor graphics, Component label, int rewardIndex, int optionIndex, int[] box) {
        Integer chosen = selectedChoices.get(rewardIndex);
        boolean isSelected = chosen != null && chosen == optionIndex;
        boolean hovered = ui.clickable(graphics, box[0], box[1], box[2], box[3],
                Component.translatable(isSelected ? "questlines.narration.choice_selected" : "questlines.narration.choice", label),
                () -> selectedChoices.put(rewardIndex, optionIndex));
        if (isSelected) {
            graphics.fill(box[0], box[1], box[2], box[3], Theme.color(ThemeColor.GOLD));
            graphics.fill(box[0] + 1, box[1] + 1, box[2] - 1, box[3] - 1, Theme.color(ThemeColor.HIGHLIGHT_BACKGROUND));
        } else if (hovered) {
            graphics.fill(box[0], box[1], box[2], box[3], Theme.color(ThemeColor.CHOICE_HOVER));
        }
    }

    private static @Nullable String countLabel(int count) {
        return count > 1 ? String.valueOf(count) : null;
    }

    /** The quests that need this one, each a link that opens it. */
    private int renderUnlocks(QuestDetailPanel.Frame f, List<Identifier> dependents, int y) {
        List<QuestView> targets = new ArrayList<>();
        for (Identifier depId : dependents) {
            QuestView target = ClientQuestData.quest(depId);
            if (target != null) {
                targets.add(target);
            }
        }
        if (targets.isEmpty()) {
            return y;
        }
        GuiGraphicsExtractor graphics = f.graphics();
        int left = f.left();
        int width = f.width();
        y = column.header(graphics, Component.translatable("questlines.screen.unlocks"), left, y, width);
        for (QuestView target : targets) {
            QuestState depState = ClientQuestData.state(target.id());
            boolean hovered = ui.clickable(graphics, left, y - 1, left + width, y + 10, BookNarration.node(target), () -> openQuest.accept(target.id()));
            BookUi.badge(graphics, Theme.badge(depState, depState == QuestState.COMPLETED && !target.autoClaim()), left, y, 8);
            Component label = target.title().copy().withStyle(hovered ? ChatFormatting.UNDERLINE : ChatFormatting.RESET);
            graphics.text(ui.font, GuiUtil.ellipsize(ui.font, label, width - 10), left + 9, y, Theme.color(ThemeColor.TEXT_DARK), false);
            y += 11;
        }
        return y + 2;
    }

    /** Items the quest unlocks through Item Restrictions, as a grid of slots. */
    private int renderUnlockedItems(QuestDetailPanel.Frame f, List<ItemStack> items, int y) {
        y = column.header(f.graphics(), Component.translatable("questlines.screen.unlocks_items"), f.left(), y, f.width());
        int gap = 2;
        int stride = ICON + gap;
        int cols = Math.max(1, (f.width() + gap) / stride);
        int col = 0;
        for (ItemStack item : items) {
            column.iconSlot(f.graphics(), item, f.left() + col * stride, y, null);
            col++;
            if (col >= cols) {
                col = 0;
                y += stride;
            }
        }
        if (col > 0) {
            y += ICON;
        }
        return y + 4;
    }
}
