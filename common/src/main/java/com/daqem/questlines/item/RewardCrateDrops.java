package com.daqem.questlines.item;

import com.daqem.knot.Knot;
import com.daqem.knot.events.EventResult;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.reward.RewardTable;
import com.daqem.questlines.config.QuestlinesServerConfig;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Drops Reward Crates of tables that opt in with {@code crate_drops} when a player kills a mob.
 */
public final class RewardCrateDrops {

    private RewardCrateDrops() {
    }

    public static void init() {
        Knot.Events.Entity.PLAYER_KILL_ENTITY.register((player, entity, source) -> {
            onKill(player, entity);
            return EventResult.PASS;
        });
    }

    private static void onKill(ServerPlayer player, LivingEntity entity) {
        if (entity instanceof Player || !QuestlinesServerConfig.CRATES_ENABLED.get()
                || !QuestlinesServerConfig.CRATE_MOB_DROPS.get()
                || !(entity.level() instanceof ServerLevel level)) {
            return;
        }
        for (RewardTable table : drops(QuestBook.get().rewardTables().values(), entity.getType(), player.getRandom())) {
            entity.spawnAtLocation(level, RewardCrateItem.create(table, 1));
        }
    }

    /**
     * The tables whose crate drops from one kill of {@code mob}: each table that drops from it rolls its chance with
     * {@code random}, in order. Tables that do not drop from the mob do not roll.
     */
    static List<RewardTable> drops(Collection<RewardTable> tables, EntityType<?> mob, RandomSource random) {
        List<RewardTable> dropped = new ArrayList<>();
        for (RewardTable table : tables) {
            RewardTable.CrateDrops drops = table.crateDrops();
            if (drops == null || !drops.dropsFrom(mob)) {
                continue;
            }
            if (random.nextFloat() < drops.chance()) {
                dropped.add(table);
            }
        }
        return dropped;
    }
}
