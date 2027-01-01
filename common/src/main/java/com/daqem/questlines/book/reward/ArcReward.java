package com.daqem.questlines.book.reward;

import com.daqem.arc.api.player.ArcServerPlayer;
import com.daqem.arc.api.reward.IReward;
import com.daqem.arc.data.ActionData;
import com.daqem.questlines.Questlines;
import com.daqem.questlines.integration.arc.PlayerActionData;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/**
 * Wraps any Arc {@link IReward} so all Arc rewards can be granted as quest rewards or {@code on_complete} actions.
 */
public class ArcReward extends Reward {

    public static final Identifier TYPE = Identifier.fromNamespaceAndPath(Questlines.MOD_ID, "arc");

    private final IReward arcReward;

    public ArcReward(@Nullable Component title, @Nullable ItemStackTemplate icon, IReward arcReward) {
        super(title, icon);
        this.arcReward = arcReward;
    }

    public IReward arcReward() {
        return arcReward;
    }

    @Override
    public Identifier type() {
        return TYPE;
    }

    @Override
    public void grant(ServerPlayer player) {
        if (!(player instanceof ArcServerPlayer arcPlayer)) {
            return;
        }
        ActionData actionData = PlayerActionData.builder(arcPlayer, null).build();
        if (arcReward.passedChance(actionData)) {
            arcReward.apply(actionData);
        }
    }

    @Override
    protected Component describe() {
        return arcReward.getDescription();
    }

    @Override
    protected @Nullable ItemStackTemplate defaultIcon() {
        Identifier id = arcReward.getType().getIdentifier();
        return switch (id.getPath()) {
            case "heal" -> new ItemStackTemplate(Items.GOLDEN_APPLE);
            case "feed" -> new ItemStackTemplate(Items.COOKED_BEEF);
            case "cleanse_effects" -> new ItemStackTemplate(Items.MILK_BUCKET);
            case "teleport_player" -> new ItemStackTemplate(Items.ENDER_PEARL);
            case "play_sound" -> new ItemStackTemplate(Items.NOTE_BLOCK);
            case "give_recipes" -> new ItemStackTemplate(Items.KNOWLEDGE_BOOK);
            case "repair_held_item", "repair_all_armor" -> new ItemStackTemplate(Items.ANVIL);
            case "enchant_item" -> new ItemStackTemplate(Items.ENCHANTED_BOOK);
            case "strike_lightning" -> new ItemStackTemplate(Items.TRIDENT);
            case "job_exp" -> new ItemStackTemplate(Items.EXPERIENCE_BOTTLE);
            case "job_coin" -> new ItemStackTemplate(Items.GOLD_NUGGET);
            case "job_exp_multiplier" -> new ItemStackTemplate(Items.NETHER_STAR);
            default -> new ItemStackTemplate(Items.AMETHYST_SHARD);
        };
    }
}
