package com.daqem.questlines.book.reward;

import com.daqem.questlines.Questlines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Lets the player pick one reward from a list of options when claiming the quest.
 */
public class ChoiceReward extends Reward {

    public static final Identifier TYPE = Questlines.API.getId("choice");

    private final List<Reward> options;

    public ChoiceReward(@Nullable Component title, @Nullable ItemStackTemplate icon, List<Reward> options) {
        super(title, icon);
        this.options = List.copyOf(options);
    }

    public List<Reward> options() {
        return options;
    }

    @Override
    public Identifier type() {
        return TYPE;
    }

    @Override
    public void grant(ServerPlayer player) {
        if (!options.isEmpty()) {
            options.getFirst().grant(player);
        }
    }

    public boolean grantChoice(ServerPlayer player, int index) {
        if (index < 0 || index >= options.size()) {
            return false;
        }
        options.get(index).grant(player);
        return true;
    }

    @Override
    protected Component describe() {
        return Questlines.API.translatable("reward.choice", options.size());
    }

    @Override
    protected @Nullable ItemStackTemplate defaultIcon() {
        return new ItemStackTemplate(Items.CHEST);
    }
}
