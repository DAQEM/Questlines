package com.daqem.questlines.book.objective;

import com.daqem.questlines.client.gui.GuiUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The icons the quest book cycles through for tag and multi-target objectives. */
class ObjectiveIconsTest {

    private static final class IconObjective extends Objective {
        private final List<ItemStackTemplate> icons;
        private final @Nullable ItemStackTemplate single;

        IconObjective(@Nullable ItemStackTemplate explicit, @Nullable ItemStackTemplate single, List<ItemStackTemplate> icons) {
            super(new ObjectiveProperties("o", 1, false, null, explicit));
            this.single = single;
            this.icons = icons;
        }

        @Override
        public Identifier type() {
            return Identifier.fromNamespaceAndPath("test", "icons");
        }

        @Override
        public ObjectiveKind kind() {
            return ObjectiveKind.EVENT;
        }

        @Override
        protected Component describe() {
            return Component.literal("icons");
        }

        @Override
        protected @Nullable ItemStackTemplate defaultIcon() {
            return single;
        }

        @Override
        protected List<ItemStackTemplate> defaultIcons() {
            return icons;
        }
    }

    @Test
    void explicitIconWinsOverTagMembers() {
        ItemStackTemplate explicit = new ItemStackTemplate(Items.DIAMOND);
        IconObjective objective = new IconObjective(explicit, null,
                List.of(new ItemStackTemplate(Items.OAK_LOG), new ItemStackTemplate(Items.BIRCH_LOG)));
        assertEquals(List.of(explicit), objective.displayIcons());
    }

    @Test
    void fallsBackToTheSingleDefaultIcon() {
        ItemStackTemplate single = new ItemStackTemplate(Items.STONE);
        assertEquals(List.of(single), new IconObjective(null, single, List.of()).displayIcons());
        assertTrue(new IconObjective(null, null, List.of()).displayIcons().isEmpty());
    }

    @Test
    void capsTheCycleLength() {
        List<ItemStackTemplate> many = BuiltInRegistries.ITEM.stream()
                .filter(item -> item != Items.AIR)
                .limit(Objective.MAX_ICONS + 10L)
                .map(ItemStackTemplate::new)
                .toList();
        List<ItemStackTemplate> shown = new IconObjective(null, null, many).displayIcons();
        assertEquals(Objective.MAX_ICONS, shown.size());
        assertEquals(many.getFirst(), shown.getFirst());
    }

    @Test
    void itemMatcherIconsForAnItemIsThatItem() {
        assertEquals(List.of(new ItemStackTemplate(Items.COBBLESTONE)), ItemMatcher.parse("minecraft:cobblestone").icons(8));
        // Tags are bound by a loaded server; without one a tag simply has no members yet.
        assertTrue(ItemMatcher.parse("#minecraft:logs").icons(8).isEmpty());
    }

    @Test
    void cycleIndexAdvancesOncePerSecondAndWraps() {
        assertEquals(0, GuiUtil.cycleIndex(3, 0));
        assertEquals(0, GuiUtil.cycleIndex(3, GuiUtil.CYCLE_MILLIS - 1));
        assertEquals(1, GuiUtil.cycleIndex(3, GuiUtil.CYCLE_MILLIS));
        assertEquals(2, GuiUtil.cycleIndex(3, GuiUtil.CYCLE_MILLIS * 2));
        assertEquals(0, GuiUtil.cycleIndex(3, GuiUtil.CYCLE_MILLIS * 3));
        assertEquals(0, GuiUtil.cycleIndex(0, 12345));
    }
}
