package com.daqem.questlines.item;

import com.daqem.knot.Knot;
import com.daqem.questlines.Questlines;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.reward.Reward;
import com.daqem.questlines.book.reward.RewardTable;
import com.daqem.questlines.config.QuestlinesServerConfig;
import com.daqem.questlines.network.ClientboundCrateOpenPacket;
import com.daqem.questlines.network.view.RewardView;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * A Reward Crate holds one roll of a reward table. Opening it rolls the table, grants the result and shows the roll on
 * the opening screen. The table id lives in the stack's custom data under {@value #TABLE_KEY}, so
 * {@code /give @s questlines:reward_crate[custom_data={reward_table:"ns:table"}]} also works.
 */
public class RewardCrateItem extends Item {

    public static final String TABLE_KEY = "reward_table";

    public RewardCrateItem(Properties properties) {
        super(properties);
    }

    /** A crate stack for {@code table}, named in its lore and styled by the table's {@code crate} look. */
    public static ItemStack create(RewardTable table, int count) {
        return template(table, count).create();
    }

    public static ItemStackTemplate template(RewardTable table, int count) {
        CompoundTag tag = new CompoundTag();
        tag.putString(TABLE_KEY, table.id().toString());
        DataComponentPatch.Builder patch = DataComponentPatch.builder()
                .set(DataComponents.CUSTOM_DATA, CustomData.of(tag))
                .set(DataComponents.LORE, new ItemLore(List.of(
                        table.title().copy().withStyle(style -> style.withItalic(false).withColor(ChatFormatting.GRAY)))));
        RewardTable.CrateLook look = table.crateLook();
        if (look != null) {
            if (look.name() != null) {
                patch.set(DataComponents.ITEM_NAME, look.name());
            }
            if (look.color() != null) {
                // The item model tints the planks with the dye color; the "Dyed" tooltip line is hidden.
                patch.set(DataComponents.DYED_COLOR, new DyedItemColor(look.color()));
                patch.set(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT.withHidden(DataComponents.DYED_COLOR, true));
            }
            if (look.glow()) {
                patch.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
            }
        }
        return new ItemStackTemplate(QuestlinesItems.REWARD_CRATE.get().builtInRegistryHolder(), count, patch.build());
    }

    public static @Nullable Identifier tableId(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) {
            return null;
        }
        return data.copyTag().getString(TABLE_KEY).map(Identifier::tryParse).orElse(null);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer serverPlayer && open(serverPlayer, player.getItemInHand(hand))) {
            // Opening the last crate empties the held slot, and the rolled items may land in it. Without this the
            // emptied crate stack stays the "held item" result and vanilla clears the hand, deleting those items.
            return InteractionResult.SUCCESS.heldItemTransformedTo(player.getItemInHand(hand));
        }
        return InteractionResult.SUCCESS;
    }

    /** Opens one crate from {@code stack}: rolls its table, grants the result and plays the opening screen. */
    public static boolean open(ServerPlayer player, ItemStack stack) {
        if (!QuestlinesServerConfig.CRATES_ENABLED.get()) {
            player.sendSystemMessage(Component.translatableWithFallback("questlines.crate.disabled",
                    "Reward crates are turned off on this server."), true);
            return false;
        }
        Identifier id = tableId(stack);
        RewardTable table = id == null ? null : QuestBook.get().rewardTable(id);
        if (table == null || table.entries().isEmpty()) {
            player.sendSystemMessage(Component.translatableWithFallback("questlines.crate.unknown",
                    "This crate's reward table no longer exists."), true);
            return false;
        }
        int index = table.rollIndex(player.getRandom());
        Reward rolled = table.entries().get(index).reward();
        player.awardStat(Stats.ITEM_USED.get(stack.getItem()));
        stack.consume(1, player);
        rolled.grant(player);
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.BARREL_OPEN,
                SoundSource.PLAYERS, 0.8F, 1.0F);
        // A table with a hidden preview only reveals what was rolled.
        List<RewardView.Option> options = options(table);
        Knot.NETWORKING.sendToPlayer(player, table.hidePreview()
                ? new ClientboundCrateOpenPacket(table.title(), List.of(options.get(index)), 0)
                : new ClientboundCrateOpenPacket(table.title(), options, index));
        Questlines.API.LOGGER.debug("{} opened a {} crate and rolled entry {}", player.getName().getString(), id, index);
        return true;
    }

    private static List<RewardView.Option> options(RewardTable table) {
        List<RewardView.Option> options = new ArrayList<>();
        for (RewardTable.Entry entry : table.entries()) {
            Reward reward = entry.reward();
            options.add(new RewardView.Option(reward.displayText(), Optional.ofNullable(reward.displayIcon()),
                    reward.displayCount(), table.hidePreview() ? -1F : table.chanceOf(entry), Optional.ofNullable(reward.receivedItem())));
        }
        return options;
    }
}
