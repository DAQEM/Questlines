package com.daqem.questlines.editor;

import com.daqem.knot.Knot;
import com.daqem.questlines.Questlines;
import com.daqem.questlines.api.QuestlinesPermissions;
import com.daqem.questlines.config.QuestlinesServerConfig;
import com.daqem.questlines.engine.Playtest;
import com.daqem.questlines.engine.QuestStatistics;
import com.daqem.questlines.network.ClientboundPackmakerPacket;
import com.daqem.questlines.network.ServerboundPackmakerPacket;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.item.crafting.display.SlotDisplayContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * Server side of the packmaker tools (FEATURES.md §7.5) that are not draft edits: playtest controls, the stats
 * overlay data and the item sources of bulk generation, see {@link ServerboundPackmakerPacket}. Playtest controls need
 * {@code questlines.command.playtest} or the editor permission, stats {@code questlines.command.stats} or the editor
 * permission, item sources the editor permission.
 */
public final class PackmakerServer {

    private PackmakerServer() {
    }

    private static void reply(ServerPlayer player, ClientboundPackmakerPacket.Response response) {
        Knot.NETWORKING.sendToPlayer(player, new ClientboundPackmakerPacket(response));
    }

    /**
     * Nobody may playtest while {@code editor.enabled} is off in the server config. Otherwise editors always may, and
     * others need {@link QuestlinesPermissions#PLAYTEST}.
     */
    public static boolean mayPlaytest(ServerPlayer player) {
        return QuestlinesServerConfig.EDITOR_ENABLED.get()
                && (QuestlinesPermissions.canEdit(player) || QuestlinesPermissions.PLAYTEST.check(player));
    }

    /** Editors may always see the stats; others need {@link QuestlinesPermissions#STATS}, as for the command. */
    public static boolean mayViewStats(ServerPlayer player) {
        return QuestlinesPermissions.canEdit(player) || QuestlinesPermissions.STATS.check(player);
    }

    public static void handle(ServerPlayer player, ServerboundPackmakerPacket.Request request) {
        boolean allowed = switch (request) {
            // Leaving is always allowed, so nobody gets stuck in playtest when the editor is turned off meanwhile.
            case ServerboundPackmakerPacket.PlaytestControl control ->
                    control.op() == ServerboundPackmakerPacket.PlaytestOp.STOP || mayPlaytest(player);
            case ServerboundPackmakerPacket.FetchStats ignored -> mayViewStats(player);
            case ServerboundPackmakerPacket.FetchItems ignored -> QuestlinesPermissions.canEdit(player);
        };
        if (!allowed) {
            reply(player, new ClientboundPackmakerPacket.Failed("questlines.editor.denied"));
            return;
        }
        try {
            switch (request) {
                case ServerboundPackmakerPacket.PlaytestControl control -> {
                    // A refused control means the client's idea of the playtest state is off: send it the real one.
                    if (!Playtest.control(player, control.op(), control.quest().orElse(null), control.objective(), control.value())) {
                        Playtest.sendState(player);
                    }
                }
                case ServerboundPackmakerPacket.FetchStats ignored -> {
                    MinecraftServer server = player.level().getServer();
                    reply(player, ClientboundPackmakerPacket.Stats.of(QuestStatistics.enabled(), QuestStatistics.stats(server)));
                }
                case ServerboundPackmakerPacket.FetchItems fetch -> reply(player, items(player, fetch));
            }
        } catch (RuntimeException e) {
            Questlines.API.LOGGER.warn("Packmaker request {} from {} failed", request.kind(), player.getScoreboardName(), e);
            reply(player, new ClientboundPackmakerPacket.Failed("questlines.editor.error.unknown"));
        }
    }

    /** Resolves a bulk generation source to its items, or to an error key. */
    static ClientboundPackmakerPacket.Items items(ServerPlayer player, ServerboundPackmakerPacket.FetchItems fetch) {
        String value = fetch.value().trim();
        String filter = fetch.filter().trim();
        Map<Identifier, Integer> items;
        try {
            items = switch (fetch.source()) {
                case TAG -> tag(value);
                case RECIPE -> recipes(player.level().getServer(), player, value, filter);
                case CHEST -> chest(player);
            };
        } catch (SourceException e) {
            return new ClientboundPackmakerPacket.Items(List.of(), Optional.of(e.getMessage()));
        }
        List<ClientboundPackmakerPacket.ItemCount> list = items.entrySet().stream().limit(BulkGenerator.MAX_QUESTS)
                .map(entry -> new ClientboundPackmakerPacket.ItemCount(entry.getKey(), entry.getValue()))
                .toList();
        return new ClientboundPackmakerPacket.Items(list, items.isEmpty() ? Optional.of("questlines.bulk.error.empty") : Optional.empty());
    }

    private static final class SourceException extends RuntimeException {
        SourceException(String key) {
            super(key, null, false, false);
        }
    }

    private static Identifier id(String text) {
        Identifier id = Identifier.tryParse(text.startsWith("#") ? text.substring(1) : text);
        if (id == null) {
            throw new SourceException("questlines.bulk.error.id");
        }
        return id;
    }

    /** Items of an item tag in tag order, or the items of a block tag when no item tag has that id. */
    static Map<Identifier, Integer> tag(String value) {
        Identifier id = id(value);
        Map<Identifier, Integer> items = new LinkedHashMap<>();
        for (Holder<Item> holder : BuiltInRegistries.ITEM.getTagOrEmpty(TagKey.create(Registries.ITEM, id))) {
            add(items, holder.value(), 1);
        }
        if (items.isEmpty()) {
            for (Holder<Block> holder : BuiltInRegistries.BLOCK.getTagOrEmpty(TagKey.create(Registries.BLOCK, id))) {
                add(items, holder.value().asItem(), 1);
            }
        }
        return items;
    }

    /**
     * Outputs of every recipe of a recipe type (empty or {@code any}: every type), optionally only outputs in an item
     * tag, sorted by item id.
     */
    static Map<Identifier, Integer> recipes(MinecraftServer server, ServerPlayer player, String type, String filter) {
        RecipeType<?> recipeType = null;
        if (!type.isEmpty() && !type.equals("any")) {
            recipeType = BuiltInRegistries.RECIPE_TYPE.getValue(id(type));
            if (recipeType == null) {
                throw new SourceException("questlines.bulk.error.recipe_type");
            }
        } else if (filter.isEmpty()) {
            throw new SourceException("questlines.bulk.error.recipe_filter");
        }
        TagKey<Item> tag = filter.isEmpty() ? null : TagKey.create(Registries.ITEM, id(filter));
        var context = SlotDisplayContext.fromLevel(player.level());
        Map<Identifier, Integer> items = new TreeMap<>();
        for (RecipeHolder<?> holder : server.getRecipeManager().getRecipes()) {
            Recipe<?> recipe = holder.value();
            if (recipeType != null && recipe.getType() != recipeType) {
                continue;
            }
            for (RecipeDisplay display : recipe.display()) {
                ItemStack result = display.result().resolveForFirstStack(context);
                if (!result.isEmpty() && (tag == null || result.typeHolder().is(tag))) {
                    add(items, result.getItem(), 1);
                }
            }
        }
        return items;
    }

    /** The items of the container the player is looking at, by first slot, with their total counts. */
    static Map<Identifier, Integer> chest(ServerPlayer player) {
        HitResult hit = player.pick(player.blockInteractionRange(), 1.0F, false);
        Container container = hit instanceof BlockHitResult block && hit.getType() == HitResult.Type.BLOCK
                ? HopperBlockEntity.getContainerAt(player.level(), block.getBlockPos()) : null;
        if (container == null) {
            throw new SourceException("questlines.bulk.error.no_container");
        }
        Map<Identifier, Integer> items = new LinkedHashMap<>();
        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            ItemStack stack = container.getItem(slot);
            if (!stack.isEmpty()) {
                add(items, stack.getItem(), stack.getCount());
            }
        }
        return items;
    }

    private static void add(Map<Identifier, Integer> items, Item item, int count) {
        if (item != null && item != Items.AIR) {
            items.merge(BuiltInRegistries.ITEM.getKey(item), count, Integer::sum);
        }
    }
}
