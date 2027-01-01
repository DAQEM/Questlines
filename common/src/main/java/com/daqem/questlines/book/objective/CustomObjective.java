package com.daqem.questlines.book.objective;

import com.daqem.questlines.Questlines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/**
 * API-driven objective: never auto-evaluated or manually clickable; advanced only via {@code QuestlinesApi} or commands.
 */
public class CustomObjective extends Objective {

    public static final Identifier TYPE = Identifier.fromNamespaceAndPath(Questlines.MOD_ID, "custom");

    public CustomObjective(ObjectiveProperties properties) {
        super(properties);
    }

    @Override
    public Identifier type() {
        return TYPE;
    }

    @Override
    public ObjectiveKind kind() {
        return ObjectiveKind.EVENT;
    }

    @Override
    protected Component describe() {
        return Questlines.API.translatable("objective.custom", count);
    }

    @Override
    protected @Nullable ItemStackTemplate defaultIcon() {
        return new ItemStackTemplate(Items.NETHER_STAR);
    }
}
