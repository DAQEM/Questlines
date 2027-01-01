package com.daqem.questlines.book.objective;

import com.daqem.arc.api.condition.ConditionEvaluator;
import com.daqem.arc.api.condition.ICondition;
import com.daqem.arc.api.player.ArcServerPlayer;
import com.daqem.questlines.Questlines;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.integration.arc.PlayerActionData;
import com.daqem.questlines.progress.PlayerQuestData;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * State objective that completes when all configured Arc conditions hold for the player.
 */
public class ConditionObjective extends Objective {

    public static final Identifier TYPE = Identifier.fromNamespaceAndPath(Questlines.MOD_ID, "condition");

    private final List<ICondition> conditions;

    public ConditionObjective(ObjectiveProperties properties, List<ICondition> conditions) {
        super(properties);
        this.conditions = List.copyOf(conditions);
    }

    public List<ICondition> conditions() {
        return conditions;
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
        return areMet(player, conditions) ? count : 0;
    }

    /** Evaluates all Arc conditions for a player, respecting each condition's {@code inverted} flag. */
    public static boolean areMet(ServerPlayer player, List<ICondition> conditions) {
        ConditionEvaluator.Result result = evaluate(player, conditions);
        return result != null && result.passed();
    }

    /**
     * Evaluates Arc conditions with ArcLib's diagnostic evaluator, which never dispatches actions or consumes
     * progress-like state, and explains each check. Returns {@code null} when there is nothing to evaluate.
     */
    public static ConditionEvaluator.@Nullable Result evaluate(ServerPlayer player, List<ICondition> conditions) {
        if (conditions.isEmpty() || !(player instanceof ArcServerPlayer arcPlayer)) {
            return null;
        }
        return ConditionEvaluator.evaluate(PlayerActionData.builder(arcPlayer, null).build(), conditions);
    }

    @Override
    protected Component describe() {
        if (conditions.size() == 1) {
            return conditions.getFirst().getDescription();
        }
        return Questlines.API.translatable("objective.condition");
    }

    @Override
    protected @Nullable ItemStackTemplate defaultIcon() {
        return new ItemStackTemplate(Items.COMPARATOR);
    }
}
