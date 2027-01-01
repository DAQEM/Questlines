package com.daqem.questlines.book.reward;

import com.daqem.arc.api.action.result.ActionResult;
import com.daqem.arc.api.reward.IReward;
import com.daqem.arc.api.reward.IRewardSerializer;
import com.daqem.arc.api.reward.IRewardType;
import com.daqem.arc.data.ActionData;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class ArcRewardTest {

    /** An Arc reward of a given type that only describes itself and counts how often it is applied. */
    private static final class FakeArcReward implements IReward {
        private final Identifier type;
        int applied;

        FakeArcReward(String type) {
            this.type = Identifier.parse(type);
        }

        @Override
        public IRewardType<?> getType() {
            return new IRewardType<IReward>() {
                @Override
                public Identifier getIdentifier() {
                    return type;
                }

                @Override
                public IRewardSerializer<IReward> getSerializer() {
                    return null;
                }
            };
        }

        @Override
        public IRewardSerializer<? extends IReward> getSerializer() {
            return null;
        }

        @Override
        public double getChance() {
            return 1;
        }

        @Override
        public int getPriority() {
            return 0;
        }

        @Override
        public ActionResult apply(ActionData actionData) {
            applied++;
            return null;
        }

        @Override
        public boolean passedChance(ActionData actionData) {
            return true;
        }

        @Override
        public Component getName() {
            return Component.literal("Name");
        }

        @Override
        public Component getDescription(Object... args) {
            return Component.literal("Described");
        }

        @Override
        public Component getDescription() {
            return Component.literal("Heals you");
        }
    }

    @Test
    void wrapsTheArcReward() {
        FakeArcReward arc = new FakeArcReward("arc:heal");
        ArcReward reward = new ArcReward(null, null, arc);
        assertEquals("questlines:arc", reward.type().toString());
        assertSame(arc, reward.arcReward());
        assertEquals("Heals you", reward.displayText().getString());
        assertEquals("Fully healed", new ArcReward(Component.literal("Fully healed"), null, arc).displayText().getString());
    }

    @Test
    void iconsFollowTheArcRewardType() {
        Map<String, Item> icons = Map.ofEntries(
                Map.entry("arc:heal", Items.GOLDEN_APPLE),
                Map.entry("arc:feed", Items.COOKED_BEEF),
                Map.entry("arc:cleanse_effects", Items.MILK_BUCKET),
                Map.entry("arc:teleport_player", Items.ENDER_PEARL),
                Map.entry("arc:play_sound", Items.NOTE_BLOCK),
                Map.entry("arc:give_recipes", Items.KNOWLEDGE_BOOK),
                Map.entry("arc:repair_held_item", Items.ANVIL),
                Map.entry("arc:repair_all_armor", Items.ANVIL),
                Map.entry("arc:enchant_item", Items.ENCHANTED_BOOK),
                Map.entry("arc:strike_lightning", Items.TRIDENT),
                Map.entry("jobsplus:job_exp", Items.EXPERIENCE_BOTTLE),
                Map.entry("jobsplus:job_coin", Items.GOLD_NUGGET),
                Map.entry("jobsplus:job_exp_multiplier", Items.NETHER_STAR),
                Map.entry("arc:change_weather", Items.AMETHYST_SHARD));
        icons.forEach((type, item) -> assertSame(item, new ArcReward(null, null, new FakeArcReward(type)).displayIcon().item().value(), type));
        ItemStackTemplate own = new ItemStackTemplate(Items.DIAMOND);
        assertSame(own, new ArcReward(null, own, new FakeArcReward("arc:heal")).displayIcon());
    }

    @Test
    void onlyArcPlayersReceiveIt() {
        FakeArcReward arc = new FakeArcReward("arc:heal");
        new ArcReward(null, null, arc).grant(null);
        assertEquals(0, arc.applied);
    }
}
