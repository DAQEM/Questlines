package com.daqem.questlines.book.objective;

import com.daqem.questlines.Questlines;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.engine.Stages;
import com.daqem.questlines.progress.PlayerQuestData;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;
import java.util.Set;

/**
 * {@code stage}: complete while the player holds a stage (their own or a server stage). Not sticky, so losing the
 * stage before the quest completes undoes the objective.
 */
public class StageObjective extends Objective {

    public static final Identifier TYPE = Identifier.fromNamespaceAndPath(Questlines.MOD_ID, "stage");

    private final String stage;

    public StageObjective(ObjectiveProperties properties, String stage) {
        super(properties);
        this.stage = stage;
    }

    public String stage() {
        return stage;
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
    public Set<StateTrigger> triggers() {
        return EnumSet.of(StateTrigger.STAGE);
    }

    @Override
    public boolean sticky() {
        return false;
    }

    @Override
    public int evaluate(ServerPlayer player, QuestBook book, PlayerQuestData data) {
        return Stages.has(player, stage) ? count() : 0;
    }

    @Override
    protected Component describe() {
        return Questlines.API.translatable("objective.stage", stage);
    }

    @Override
    protected @Nullable ItemStackTemplate defaultIcon() {
        return new ItemStackTemplate(Items.END_CRYSTAL);
    }
}
