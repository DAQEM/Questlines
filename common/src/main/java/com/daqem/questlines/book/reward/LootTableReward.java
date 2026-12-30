package com.daqem.questlines.book.reward;

import com.daqem.questlines.Questlines;
import com.daqem.questlines.book.parse.ParseContext;
import com.daqem.questlines.engine.RewardInbox;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import org.jetbrains.annotations.Nullable;

/**
 * Rolls a vanilla or datapack loot table and gives the resulting items to the player.
 */
public class LootTableReward extends Reward {

    public static final Identifier TYPE = Identifier.fromNamespaceAndPath(Questlines.MOD_ID, "loot_table");

    private final Identifier lootTable;
    private final int rolls;

    public LootTableReward(@Nullable Component title, @Nullable ItemStackTemplate icon, Identifier lootTable, int rolls) {
        super(title, icon);
        this.lootTable = lootTable;
        this.rolls = Math.max(1, rolls);
    }

    public Identifier lootTable() {
        return lootTable;
    }

    public int rolls() {
        return rolls;
    }

    @Override
    public Identifier type() {
        return TYPE;
    }

    @Override
    public void grant(ServerPlayer player) {
        ResourceKey<LootTable> key = ResourceKey.create(Registries.LOOT_TABLE, lootTable);
        LootTable table = player.level().getServer().reloadableRegistries().getLootTable(key);
        LootParams params = new LootParams.Builder(player.level())
                .withParameter(LootContextParams.ORIGIN, player.position())
                .withOptionalParameter(LootContextParams.THIS_ENTITY, player)
                .withLuck(player.getLuck())
                .create(LootContextParamSets.CHEST);
        for (int i = 0; i < rolls; i++) {
            for (ItemStack stack : table.getRandomItems(params)) {
                if (!stack.isEmpty()) {
                    RewardInbox.give(player, stack);
                }
            }
        }
    }

    @Override
    protected Component describe() {
        Component name = Component.literal(ParseContext.prettify(lootTable.getPath()));
        return rolls == 1
                ? Questlines.API.translatable("reward.loot_table", name)
                : Questlines.API.translatable("reward.loot_table.rolls", rolls, name);
    }

    @Override
    protected @Nullable ItemStackTemplate defaultIcon() {
        return new ItemStackTemplate(Items.CHEST);
    }

    @Override
    public int displayCount() {
        return rolls;
    }
}
