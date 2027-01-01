package com.daqem.questlines.client.integration.viewer;

import com.daqem.knot.client.viewer.RecipeViewer;
import com.daqem.questlines.Questlines;
import com.daqem.questlines.client.config.QuestlinesClientConfig;
import com.daqem.questlines.client.data.ClientAdminView;
import com.daqem.questlines.client.data.ClientQuestData;
import com.daqem.questlines.client.gui.QuestlinesScreens;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.network.view.RewardView;
import com.daqem.questlines.item.QuestlinesItems;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * The "Quest rewards" category of JEI and REI (through Knot's recipe viewer bridge): one entry per item reward of
 * every quest the player can see, with the quest's icon as input and the received item as output, so looking up the
 * uses or recipes of an item lists the quests that give it. Rewards that give no item (experience, commands...),
 * hidden quests and hidden rewards are left out. Clicking an entry's label opens the book at its quest. The entries
 * are read again whenever the server sends a new book (on join, {@code /reload} and {@code /questlines reload}).
 */
public final class QuestRewardRecipes {

    public static final Identifier CATEGORY = Identifier.fromNamespaceAndPath(Questlines.MOD_ID, "quest_rewards");

    private QuestRewardRecipes() {
    }

    /** Suffix of an entry id after its quest's path: {@code /reward_<index>} or {@code /reward_<index>_<option>}. */
    private static final String REWARD = "/reward_";

    public static void register() {
        RecipeViewer.registerCategory(new RecipeViewer.Category(CATEGORY,
                Component.translatable("questlines.viewer.quest_rewards"),
                () -> new ItemStack(QuestlinesItems.QUEST_BOOK.get()),
                QuestRewardRecipes::recipes).withClick(QuestRewardRecipes::open));
        // A new book (join, reload, admin view) changes which quests and rewards the player can see.
        ClientQuestData.addBookListener(QuestRewardRecipes::refresh);
    }

    public static void refresh() {
        RecipeViewer.refresh(CATEGORY);
    }

    /** Opens the book at the quest of a clicked entry. */
    static void open(RecipeViewer.Recipe recipe) {
        questOf(recipe.id()).ifPresent(QuestlinesScreens::openBook);
    }

    /** The quest an entry belongs to, from the entry's id. */
    public static Optional<Identifier> questOf(Identifier entry) {
        int at = entry.getPath().lastIndexOf(REWARD);
        return at <= 0 ? Optional.empty() : Optional.of(Identifier.fromNamespaceAndPath(entry.getNamespace(), entry.getPath().substring(0, at)));
    }

    static List<RecipeViewer.Recipe> recipes() {
        // The admin view swaps another player's book in; it is not what this player can see.
        if (!QuestlinesClientConfig.RECIPE_VIEWER_REWARDS.get() || ClientAdminView.active()) {
            return List.of();
        }
        return recipes(ClientQuestData.allQuests());
    }

    /** A reward item of a quest: the quest's icon as input and the reward as output. */
    public record Entry(Identifier id, Component label, Optional<ItemStackTemplate> input, ItemStackTemplate output, int count) {

        RecipeViewer.Recipe toRecipe() {
            ItemStack stack = output.create();
            stack.setCount(Math.clamp(count, 1, Math.max(1, stack.getMaxStackSize())));
            return new RecipeViewer.Recipe(id, label, input.map(ItemStackTemplate::create).orElse(ItemStack.EMPTY), stack);
        }
    }

    public static List<RecipeViewer.Recipe> recipes(Collection<QuestView> quests) {
        List<RecipeViewer.Recipe> recipes = new ArrayList<>();
        for (Entry entry : entries(quests)) {
            RecipeViewer.Recipe recipe = entry.toRecipe();
            if (!recipe.output().isEmpty()) {
                recipes.add(recipe);
            }
        }
        return recipes;
    }

    /** One entry per shown item reward, and per item option of choice, random and table rewards. */
    public static List<Entry> entries(Collection<QuestView> quests) {
        List<Entry> entries = new ArrayList<>();
        for (QuestView quest : quests) {
            if (QuestView.isPlaceholderId(quest.id()) || quest.detailsHidden()) {
                continue;
            }
            List<RewardView> rewards = quest.rewards();
            for (int i = 0; i < rewards.size(); i++) {
                RewardView reward = rewards.get(i);
                String base = quest.id().getPath() + REWARD + i;
                add(entries, quest, base, reward.text(), reward.item(), reward.count());
                List<RewardView.Option> options = reward.options();
                for (int j = 0; j < options.size(); j++) {
                    RewardView.Option option = options.get(j);
                    add(entries, quest, base + "_" + j, option.text(), option.item(), option.count());
                }
            }
        }
        return entries;
    }

    private static void add(List<Entry> entries, QuestView quest, String path, Component text, Optional<ItemStackTemplate> item, int count) {
        if (item.isEmpty() || QuestView.isHidden(text)) {
            return;
        }
        Component label = Component.translatable("questlines.viewer.quest_reward", quest.title(), text);
        entries.add(new Entry(Identifier.fromNamespaceAndPath(quest.id().getNamespace(), path), label, quest.icon(), item.get(), count));
    }
}
