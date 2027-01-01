package com.daqem.questlines.item;

import com.daqem.knot.Knot;
import com.daqem.knot.registry.Registry;
import com.daqem.knot.registry.RegistryEntry;
import com.daqem.knot.registry.creativetab.VanillaTabs;
import com.daqem.questlines.Questlines;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;

/**
 * Items registered by Questlines.
 */
public final class QuestlinesItems {

    public static final Registry<Item> ITEMS = Knot.REGISTRAR.createRegistry(BuiltInRegistries.ITEM, Questlines.MOD_ID);

    public static final RegistryEntry<QuestBookItem> QUEST_BOOK = ITEMS.register("quest_book",
            key -> new QuestBookItem(new Item.Properties().setId(key).stacksTo(1)));

    public static final RegistryEntry<RewardCrateItem> REWARD_CRATE = ITEMS.register("reward_crate",
            key -> new RewardCrateItem(new Item.Properties().setId(key)));

    private QuestlinesItems() {
    }

    public static void init() {
        ITEMS.register();
        Knot.CREATIVE_TABS_REGISTRY.modify(VanillaTabs.TOOLS_AND_UTILITIES, populator -> populator.add(QUEST_BOOK.get()));
        RewardCrateDrops.init();
    }
}
