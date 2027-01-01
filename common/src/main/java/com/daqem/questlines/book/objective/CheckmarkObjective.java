package com.daqem.questlines.book.objective;

import com.daqem.questlines.Questlines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStackTemplate;
import org.jetbrains.annotations.Nullable;

/**
 * Completed by ticking it in the quest book. Useful for "read this" quests.
 */
public class CheckmarkObjective extends Objective {

    public static final Identifier TYPE = Identifier.fromNamespaceAndPath(Questlines.MOD_ID, "checkmark");

    public CheckmarkObjective(ObjectiveProperties properties) {
        super(new ObjectiveProperties(properties.id(), 1, properties.optional(), properties.hiddenUntilPrevious(), properties.title(), properties.icon()));
    }

    @Override
    public Identifier type() {
        return TYPE;
    }

    @Override
    public ObjectiveKind kind() {
        return ObjectiveKind.CHECKMARK;
    }

    @Override
    protected Component describe() {
        return Questlines.API.translatable("objective.checkmark");
    }

    @Override
    protected @Nullable ItemStackTemplate defaultIcon() {
        return null;
    }
}
