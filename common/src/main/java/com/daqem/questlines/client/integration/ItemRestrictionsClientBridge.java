package com.daqem.questlines.client.integration;

import com.daqem.itemrestrictions.client.RestrictionTooltips;
import com.daqem.itemrestrictions.data.ItemRestriction;
import com.daqem.itemrestrictions.data.ItemRestrictionManager;
import com.daqem.questlines.client.gui.QuestlinesScreens;
import com.daqem.questlines.integration.itemrestrictions.ItemRestrictionsCompat;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Direct client bindings against ItemRestrictions. Only loaded when ItemRestrictions is installed.
 */
final class ItemRestrictionsClientBridge {

    private static final int MAX_PREVIEW_ITEMS = 24;

    private ItemRestrictionsClientBridge() {
    }

    static void init() {
        RestrictionTooltips.registerOpener(ItemRestrictionsCompat.QUEST_UNLOCK_KIND,
                reference -> QuestlinesScreens.openBook(reference.id()));
    }

    static List<ItemStack> unlockedItemsForQuest(Identifier questId) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null) {
            return List.of();
        }
        List<ItemRestriction> restrictions = ItemRestrictionManager.getInstance()
                .getRestrictionsUnlockedBy(minecraft.player, ItemRestrictionsCompat.QUEST_UNLOCK_KIND, questId);
        if (restrictions.isEmpty()) {
            return List.of();
        }
        Set<Item> seen = new LinkedHashSet<>();
        List<ItemStack> stacks = new ArrayList<>();
        var registries = minecraft.level.registryAccess();
        for (ItemRestriction restriction : restrictions) {
            for (ItemStack target : restriction.getTargets(registries)) {
                if (target.isEmpty()) {
                    continue;
                }
                if (seen.add(target.getItem())) {
                    stacks.add(target.copyWithCount(1));
                    if (stacks.size() >= MAX_PREVIEW_ITEMS) {
                        return stacks;
                    }
                }
            }
            if (stacks.isEmpty() && restriction.getIcon() != null && !restriction.getIcon().isEmpty()
                    && BuiltInRegistries.ITEM.getKey(restriction.getIcon().getItem()) != null
                    && seen.add(restriction.getIcon().getItem())) {
                stacks.add(restriction.getIcon().copyWithCount(1));
            }
        }
        return stacks;
    }
}
