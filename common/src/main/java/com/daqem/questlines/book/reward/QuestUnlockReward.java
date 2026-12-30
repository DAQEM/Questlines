package com.daqem.questlines.book.reward;

import com.daqem.questlines.Questlines;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.engine.AdminChanges;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/**
 * Force-unlocks (or force-completes when {@code complete} is true) another quest for the player.
 */
public class QuestUnlockReward extends Reward {

    public static final Identifier TYPE = Identifier.fromNamespaceAndPath(Questlines.MOD_ID, "quest_unlock");

    private final Identifier targetQuest;
    private final boolean complete;

    public QuestUnlockReward(@Nullable Component title, @Nullable ItemStackTemplate icon,
                             Identifier targetQuest, boolean complete) {
        super(title, icon);
        this.targetQuest = targetQuest;
        this.complete = complete;
    }

    public Identifier targetQuest() {
        return targetQuest;
    }

    public boolean complete() {
        return complete;
    }

    @Override
    public Identifier type() {
        return TYPE;
    }

    @Override
    public void grant(ServerPlayer player) {
        if (complete) {
            AdminChanges.forceComplete(player, targetQuest);
        } else {
            AdminChanges.forceUnlock(player, targetQuest);
        }
    }

    @Override
    protected Component describe() {
        return Questlines.API.translatable(complete ? "reward.quest_complete" : "reward.quest_unlock", QuestBook.get().questTitle(targetQuest));
    }

    @Override
    protected @Nullable ItemStackTemplate defaultIcon() {
        return QuestBook.get().questIcon(targetQuest, Items.TRIAL_KEY);
    }
}
