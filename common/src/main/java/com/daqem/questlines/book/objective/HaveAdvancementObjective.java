package com.daqem.questlines.book.objective;

import com.daqem.questlines.Questlines;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.progress.PlayerQuestData;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/**
 * State objective that completes when the player already holds (or earns) the given advancement.
 */
public class HaveAdvancementObjective extends Objective {

    public static final Identifier TYPE = Identifier.fromNamespaceAndPath(Questlines.MOD_ID, "have_advancement");

    private final Identifier advancement;

    public HaveAdvancementObjective(ObjectiveProperties properties, Identifier advancement) {
        super(properties);
        this.advancement = advancement;
    }

    public Identifier advancement() {
        return advancement;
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
        AdvancementHolder holder = player.level().getServer().getAdvancements().get(advancement);
        if (holder == null) {
            return 0;
        }
        return player.getAdvancements().getOrStartProgress(holder).isDone() ? count : 0;
    }

    @Override
    protected Component describe() {
        return Questlines.API.translatable("objective.have_advancement", DisplayNames.advancement(advancement));
    }

    @Override
    protected @Nullable ItemStackTemplate defaultIcon() {
        return new ItemStackTemplate(Items.KNOWLEDGE_BOOK);
    }
}
