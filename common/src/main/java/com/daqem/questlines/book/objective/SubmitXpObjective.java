package com.daqem.questlines.book.objective;

import com.daqem.questlines.Questlines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/**
 * Hand-in objective that consumes experience points or levels when submitted.
 */
public class SubmitXpObjective extends Objective {

    public static final Identifier TYPE = Identifier.fromNamespaceAndPath(Questlines.MOD_ID, "submit_xp");

    private final boolean levels;

    public SubmitXpObjective(ObjectiveProperties properties, boolean levels) {
        super(properties);
        this.levels = levels;
    }

    public boolean levels() {
        return levels;
    }

    @Override
    public Identifier type() {
        return TYPE;
    }

    @Override
    public ObjectiveKind kind() {
        return ObjectiveKind.HAND_IN;
    }

    @Override
    public int peekSubmit(ServerPlayer player, int missing) {
        if (levels) {
            return Math.min(missing, Math.max(0, player.experienceLevel));
        }
        return Math.min(missing, currentPoints(player));
    }

    @Override
    public int consumeForSubmit(ServerPlayer player, int amount) {
        int available = peekSubmit(player, amount);
        if (available <= 0) {
            return 0;
        }
        if (levels) {
            player.giveExperienceLevels(-available);
        } else {
            player.giveExperiencePoints(-available);
        }
        return available;
    }

    public static int currentPoints(ServerPlayer player) {
        int level = player.experienceLevel;
        int points = Math.round(player.experienceProgress * player.getXpNeededForNextLevel());
        for (int i = 0; i < level; i++) {
            points += xpForLevel(i);
        }
        return Math.max(0, points);
    }

    private static int xpForLevel(int level) {
        if (level >= 30) {
            return 112 + (level - 30) * 9;
        }
        if (level >= 15) {
            return 37 + (level - 15) * 5;
        }
        return 7 + level * 2;
    }

    @Override
    protected Component describe() {
        return Questlines.API.translatable(levels ? "objective.submit_xp_levels" : "objective.submit_xp", count);
    }

    @Override
    protected @Nullable ItemStackTemplate defaultIcon() {
        return new ItemStackTemplate(Items.EXPERIENCE_BOTTLE);
    }
}
