package com.daqem.questlines.client.integration.viewer;

import com.daqem.questlines.book.QuestShape;
import com.daqem.questlines.engine.BookViews;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.network.view.RewardView;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QuestRewardRecipesTest {

    private static QuestView quest(Identifier id, boolean detailsHidden, List<RewardView> rewards) {
        return QuestView.builder(id, Identifier.fromNamespaceAndPath("test", "line"), Component.literal(id.getPath()))
                .icon(Optional.of(new ItemStackTemplate(Items.BOOK))).shape(QuestShape.SQUARE).detailsHidden(detailsHidden)
                .rewards(rewards).build();
    }

    private static RewardView item(Item item, int count) {
        Optional<ItemStackTemplate> stack = Optional.of(new ItemStackTemplate(item));
        return new RewardView(Component.literal("reward"), stack, count, RewardView.Kind.SIMPLE, List.of(), stack);
    }

    @Test
    void listsOnlyRewardsThatGiveItemsWithTheQuestAsInput() {
        Optional<ItemStackTemplate> iron = Optional.of(new ItemStackTemplate(Items.IRON_INGOT));
        RewardView choice = new RewardView(Component.literal("pick"), Optional.of(new ItemStackTemplate(Items.CHEST)), 1,
                RewardView.Kind.CHOICE, List.of(
                new RewardView.Option(Component.literal("a"), iron, 3, -1F, iron),
                new RewardView.Option(Component.literal("b"), Optional.empty(), 1, -1F),
                // An icon alone (an experience option drawn as a bottle) is not an output.
                new RewardView.Option(Component.literal("c"), Optional.of(new ItemStackTemplate(Items.EXPERIENCE_BOTTLE)), 5, -1F)));
        // A custom icon is drawn in the book; the viewer shows the item the player receives.
        RewardView emerald = new RewardView(Component.literal("emerald"), Optional.of(new ItemStackTemplate(Items.NETHER_STAR)), 3,
                RewardView.Kind.SIMPLE, List.of(), Optional.of(new ItemStackTemplate(Items.EMERALD)));
        RewardView xp = new RewardView(Component.literal("xp"), Optional.of(new ItemStackTemplate(Items.EXPERIENCE_BOTTLE)), 5);
        QuestView quest = quest(Identifier.fromNamespaceAndPath("test", "line/vault"), false, List.of(emerald, xp, choice));

        List<QuestRewardRecipes.Entry> entries = QuestRewardRecipes.entries(List.of(quest));

        assertEquals(2, entries.size());
        QuestRewardRecipes.Entry first = entries.getFirst();
        assertEquals(Identifier.fromNamespaceAndPath("test", "line/vault/reward_0"), first.id());
        assertEquals(Items.EMERALD, first.output().item().value());
        assertEquals(3, first.count());
        assertEquals(Items.BOOK, first.input().orElseThrow().item().value());
        assertEquals(Identifier.fromNamespaceAndPath("test", "line/vault/reward_2_0"), entries.get(1).id());
        assertEquals(Items.IRON_INGOT, entries.get(1).output().item().value());
    }

    @Test
    void entriesLeadBackToTheirQuest() {
        Identifier quest = Identifier.fromNamespaceAndPath("test", "line/reward_tower");
        assertEquals(Optional.of(quest), QuestRewardRecipes.questOf(Identifier.fromNamespaceAndPath("test", "line/reward_tower/reward_0")));
        assertEquals(Optional.of(quest), QuestRewardRecipes.questOf(Identifier.fromNamespaceAndPath("test", "line/reward_tower/reward_2_1")));
        assertEquals(Optional.empty(), QuestRewardRecipes.questOf(Identifier.fromNamespaceAndPath("test", "line/quest")));
    }

    @Test
    void skipsHiddenQuestsAndRewards() {
        QuestView hiddenDetails = quest(Identifier.fromNamespaceAndPath("test", "secret"), true, List.of(item(Items.DIAMOND, 1)));
        QuestView placeholder = quest(BookViews.placeholderId(Identifier.fromNamespaceAndPath("test", "other")), false,
                List.of(item(Items.DIAMOND, 1)));
        QuestView hiddenReward = quest(Identifier.fromNamespaceAndPath("test", "shown"), false,
                List.of(new RewardView(QuestView.HIDDEN, Optional.of(new ItemStackTemplate(Items.DIAMOND)), 1)));

        assertTrue(QuestRewardRecipes.entries(List.of(hiddenDetails, placeholder, hiddenReward)).isEmpty());
    }
}
