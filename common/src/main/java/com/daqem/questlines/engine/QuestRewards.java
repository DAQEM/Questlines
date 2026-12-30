package com.daqem.questlines.engine;

import com.daqem.questlines.Questlines;
import com.daqem.questlines.api.QuestlinesEvents;
import com.daqem.questlines.book.ClaimMode;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.reward.ChoiceReward;
import com.daqem.questlines.book.reward.Reward;
import com.daqem.questlines.network.ClientboundNotifyPacket;
import com.daqem.questlines.progress.PlayerQuestData;
import com.daqem.questlines.progress.QuestProgress;
import com.daqem.questlines.progress.QuestState;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Map;

/**
 * Claiming completed quests and handing out their rewards: claim modes, reward choices, {@code reward_scope} for
 * shared quests, frozen rewards and the admin commands that grant or reset rewards.
 */
public final class QuestRewards {

    private QuestRewards() {
    }

    /**
     * Claims a completed quest; {@code choices} maps the index of each choice reward to the picked option, and must
     * pick one for every choice reward. Returns whether the rewards were granted: false for an unknown quest, one that
     * is not completed or already claimed, frozen rewards, missing or invalid choices, or a cancelled
     * {@code QUEST_CLAIMING}.
     */
    public static boolean claim(ServerPlayer player, Identifier questId, Map<Integer, Integer> choices) {
        QuestBook book = QuestBook.get();
        Quest quest = book.quest(questId);
        if (quest == null) {
            return false;
        }
        PlayerQuestData data = QuestEngine.data(player);
        if (QuestStates.state(book, data, quest) != QuestState.COMPLETED) {
            return false;
        }
        if (data.rewardsFrozen()) {
            player.sendSystemMessage(Component.translatableWithFallback("questlines.message.rewards_frozen",
                    "An admin froze your quest rewards; you can claim them once they are unfrozen"));
            return false;
        }
        if (!choicesValid(quest, choices)) {
            return false;
        }
        QuestUpdate update = new QuestUpdate(player, book, data);
        boolean granted = grant(update, quest, data.getOrCreate(questId), choices);
        if (granted) {
            update.notify(quest, ClientboundNotifyPacket.Kind.CLAIMED);
        }
        update.finish();
        return granted;
    }

    /** Claims every completed quest that has no reward choice. */
    public static void claimAll(ServerPlayer player) {
        QuestBook book = QuestBook.get();
        PlayerQuestData data = QuestEngine.data(player);
        QuestUpdate update = new QuestUpdate(player, book, data);
        for (Quest quest : book.quests()) {
            if (!quest.hasChoiceReward() && QuestStates.state(book, data, quest) == QuestState.COMPLETED) {
                if (grant(update, quest, data.getOrCreate(quest.id()), Map.of())) {
                    update.notify(quest, ClientboundNotifyPacket.Kind.CLAIMED);
                }
            }
        }
        update.finish();
    }

    /** Whether the quest claims itself and is completed but not claimed yet, so its rewards are due. */
    static boolean autoClaimDue(QuestBook book, PlayerQuestData data, Quest quest) {
        return quest.claim().isAutomatic() && !quest.hasChoiceReward()
                && QuestStates.state(book, data, quest) == QuestState.COMPLETED;
    }

    static boolean choicesValid(Quest quest, Map<Integer, Integer> choices) {
        List<Reward> rewards = quest.rewards();
        for (int i = 0; i < rewards.size(); i++) {
            if (rewards.get(i) instanceof ChoiceReward choice) {
                Integer picked = choices.get(i);
                if (picked == null || picked < 0 || picked >= choice.options().size()) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Marks the quest claimed and grants the rewards the player receives. Returns false when it was already claimed,
     * rewards are frozen or a listener cancelled the claim.
     */
    static boolean grant(QuestUpdate update, Quest quest, QuestProgress progress, Map<Integer, Integer> choices) {
        if (progress.isClaimed() || update.data.rewardsFrozen()) {
            return false;
        }
        if (QuestlinesEvents.QUEST_CLAIMING.invoker().onQuestClaiming(update.player, quest).cancelsEvent()) {
            return false;
        }
        progress.setClaimed(true);
        update.changed(quest);
        if (Playtest.active(update.player)) {
            // A sandbox claim must not hand out real items, commands or stages.
            if (!quest.rewards().isEmpty()) {
                Playtest.rewardsSkipped(update.player, quest);
            }
        } else {
            List<Reward> rewards = quest.rewards();
            for (int i = 0; i < rewards.size(); i++) {
                Reward reward = rewards.get(i);
                if (receives(quest, progress, reward, i, update.player)) {
                    grantReward(update.player, quest, reward, choices.getOrDefault(i, 0));
                }
            }
        }
        QuestlinesEvents.QUEST_CLAIMED.invoker().onQuestClaimed(update.player, quest);
        return true;
    }

    private static void grantReward(ServerPlayer player, Quest quest, Reward reward, int choice) {
        try {
            if (reward instanceof ChoiceReward choiceReward) {
                choiceReward.grantChoice(player, choice);
            } else {
                reward.grant(player);
            }
        } catch (RuntimeException e) {
            Questlines.API.LOGGER.error("Failed to grant reward {} of quest {} to {}", reward.type(), quest.id(), player.getName().getString(), e);
        }
    }

    /**
     * Whether the player gets a reward of a quest they claim, by its {@code reward_scope}. Personal quests give every
     * reward. A {@code once} reward is marked as given for the round.
     */
    private static boolean receives(Quest quest, QuestProgress progress, Reward reward, int index, ServerPlayer player) {
        if (!quest.scope().isShared()) {
            return true;
        }
        return switch (reward.scope().kind()) {
            case MEMBER -> true;
            case CONTRIBUTORS -> progress.contribution(player.getUUID()) > 0;
            case TOP -> {
                int rank = progress.rank(player.getUUID());
                yield rank > 0 && rank <= reward.scope().top();
            }
            case ONCE -> progress.grantedOnce().add(index);
        };
    }

    /**
     * Grants a quest's rewards directly (admin command), without requiring completion or changing state. Returns
     * false for an unknown quest or one without rewards.
     */
    public static boolean grantDirect(ServerPlayer player, Identifier questId) {
        Quest quest = QuestBook.get().quest(questId);
        if (quest == null || quest.rewards().isEmpty()) {
            return false;
        }
        PlayerQuestData data = QuestEngine.data(player);
        QuestUpdate update = new QuestUpdate(player, QuestBook.get(), data);
        for (Reward reward : quest.rewards()) {
            try {
                reward.grant(player);
            } catch (RuntimeException e) {
                Questlines.API.LOGGER.error("Failed to directly grant reward {} of quest {} to {}",
                        reward.type(), quest.id(), player.getName().getString(), e);
            }
        }
        update.notify(quest, ClientboundNotifyPacket.Kind.CLAIMED);
        update.finish();
        return true;
    }

    /** Clears the claimed flag on a quest so the player can claim its rewards again. Returns whether it was claimed. */
    public static boolean resetClaim(ServerPlayer player, Identifier questId) {
        QuestBook book = QuestBook.get();
        Quest quest = book.quest(questId);
        if (quest == null) {
            return false;
        }
        PlayerQuestData data = QuestEngine.data(player);
        QuestProgress progress = data.get(quest.id());
        if (!progress.isClaimed()) {
            return false;
        }
        QuestUpdate update = new QuestUpdate(player, book, data);
        data.getOrCreate(quest.id()).setClaimed(false);
        update.changed(quest);
        update.finish();
        return true;
    }

    /**
     * Freezes or unfreezes a player's quest rewards. Unfreezing grants the rewards of automatically claimed quests
     * that completed while frozen. Returns whether anything changed.
     */
    public static boolean setFrozen(ServerPlayer player, boolean frozen) {
        PlayerQuestData data = QuestEngine.data(player);
        if (data.rewardsFrozen() == frozen) {
            return false;
        }
        data.setRewardsFrozen(frozen);
        QuestBook book = QuestBook.get();
        QuestUpdate update = QuestUpdate.refresh(player, book, data);
        if (!frozen) {
            for (Quest quest : book.quests()) {
                if (autoClaimDue(book, data, quest)
                        && grant(update, quest, data.getOrCreate(quest.id()), Map.of())
                        && quest.claim() != ClaimMode.AUTO_SILENT) {
                    update.notify(quest, ClientboundNotifyPacket.Kind.CLAIMED);
                }
            }
        }
        update.finish();
        return true;
    }
}
