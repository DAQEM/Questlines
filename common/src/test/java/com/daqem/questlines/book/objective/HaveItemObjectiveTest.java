package com.daqem.questlines.book.objective;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityEquipment;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class HaveItemObjectiveTest {

    /**
     * Item stacks read their item's default components, which a running server binds. Bind the few these tests use
     * (a max stack size is all a stack needs) unless something bound them already.
     */
    @BeforeAll
    static void bindItemComponents() {
        for (Item item : List.of(Items.COBBLESTONE, Items.DIRT)) {
            Holder.Reference<Item> holder = item.builtInRegistryHolder();
            if (!holder.areComponentsBound()) {
                holder.bindComponents(DataComponentMap.builder().set(DataComponents.MAX_STACK_SIZE, 64).build());
            }
        }
    }

    private static HaveItemObjective objective(int count, boolean consume) {
        return new HaveItemObjective(new ObjectiveProperties("cobble", count, false, null, null),
                ItemMatcher.parse("minecraft:cobblestone"), consume);
    }

    /** An inventory without a player: counting and removing only touch its slots. */
    private static Inventory inventory(ItemStack... stacks) {
        Inventory inventory = new Inventory(null, new EntityEquipment());
        for (int i = 0; i < stacks.length; i++) {
            inventory.setItem(i, stacks[i]);
        }
        return inventory;
    }

    @Test
    void kindAndTriggersDependOnConsume() {
        HaveItemObjective have = objective(8, false);
        assertEquals("questlines:have_item", have.type().toString());
        assertEquals(ObjectiveKind.STATE, have.kind());
        assertEquals(Set.of(StateTrigger.INVENTORY), have.triggers());
        assertFalse(have.sticky(), "dropping the items undoes the progress");
        assertFalse(have.consume());
        assertEquals(8, have.count());

        HaveItemObjective submit = objective(8, true);
        assertEquals(ObjectiveKind.HAND_IN, submit.kind());
        assertTrue(submit.consume());
        assertSame(Items.COBBLESTONE, submit.item().item());
    }

    @Test
    void countInAddsUpMatchingStacks() {
        Inventory inventory = inventory(new ItemStack(Items.COBBLESTONE, 10), new ItemStack(Items.DIRT, 5),
                new ItemStack(Items.COBBLESTONE, 64), ItemStack.EMPTY);
        assertEquals(74, objective(100, false).countIn(inventory));
        assertEquals(0, objective(1, false).countIn(inventory()));
    }

    @Test
    void removeFromTakesOnlyWhatIsAsked() {
        ItemStack first = new ItemStack(Items.COBBLESTONE, 10);
        ItemStack dirt = new ItemStack(Items.DIRT, 5);
        ItemStack second = new ItemStack(Items.COBBLESTONE, 64);
        Inventory inventory = inventory(first, dirt, second);
        int changes = inventory.getTimesChanged();

        assertEquals(15, objective(100, true).removeFrom(inventory, 15));
        assertTrue(first.isEmpty());
        assertEquals(5, dirt.getCount());
        assertEquals(59, second.getCount());
        assertTrue(inventory.getTimesChanged() > changes);

        assertEquals(59, objective(100, true).removeFrom(inventory, 500), "never more than there is");
        assertTrue(second.isEmpty());
        int after = inventory.getTimesChanged();
        assertEquals(0, objective(100, true).removeFrom(inventory, 3));
        assertEquals(after, inventory.getTimesChanged(), "nothing removed, nothing changed");
    }

    @Test
    void onlyHandInObjectivesAcceptMatchingItems() {
        HandIn cobble = new HandIn.Items(new ItemStack(Items.COBBLESTONE));
        assertTrue(objective(1, true).acceptsHandIn(cobble));
        assertFalse(objective(1, true).acceptsHandIn(new HandIn.Items(new ItemStack(Items.DIRT))));
        assertFalse(objective(1, true).acceptsHandIn(new HandIn.Fluid(Fluids.WATER)));
        assertFalse(objective(1, false).acceptsHandIn(cobble));
    }

    @Test
    void iconIsTheItemUnlessOneIsGiven() {
        assertSame(Items.COBBLESTONE, objective(1, false).displayIcon().item().value());
        ItemStackTemplate explicit = new ItemStackTemplate(Items.DIAMOND);
        HaveItemObjective withIcon = new HaveItemObjective(new ObjectiveProperties("o", 1, false, Component.literal("Get it"), explicit),
                ItemMatcher.parse("minecraft:cobblestone"), false);
        assertSame(explicit, withIcon.displayIcon());
        assertEquals("Get it", withIcon.displayText().getString());
    }
}
