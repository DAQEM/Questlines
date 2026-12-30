package com.daqem.questlines.book.objective;

import com.daqem.questlines.Questlines;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.engine.QuestStates;
import com.daqem.questlines.progress.PlayerQuestData;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/**
 * State objective that completes when another quest is completed.
 */
public class QuestObjective extends Objective {

    public static final Identifier TYPE = Identifier.fromNamespaceAndPath(Questlines.MOD_ID, "quest");

    private final Identifier targetQuest;

    public QuestObjective(ObjectiveProperties properties, Identifier targetQuest) {
        super(properties);
        this.targetQuest = targetQuest;
    }

    public Identifier targetQuest() {
        return targetQuest;
    }

    @Override
    public Identifier type() {
        return TYPE;
    }

    @Override
    public ObjectiveKind kind() {
        return ObjectiveKind.STATE;
    }

    @Override
    public int evaluate(ServerPlayer player, QuestBook book, PlayerQuestData data) {
        Identifier canonical = book.resolveQuestId(targetQuest);
        return QuestStates.isCompleted(data, canonical) ? count : 0;
    }

    @Override
    protected Component describe() {
        return Questlines.API.translatable("objective.quest", QuestBook.get().questTitle(targetQuest));
    }

    @Override
    protected @Nullable ItemStackTemplate defaultIcon() {
        return QuestBook.get().questIcon(targetQuest, Items.BOOK);
    }
}
