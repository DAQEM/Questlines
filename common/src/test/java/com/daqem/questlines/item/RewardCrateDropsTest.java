package com.daqem.questlines.item;

import com.daqem.questlines.book.reward.RewardTable;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityTypes;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Which Reward Crates one mob kill drops. The kill event, the config switches and spawning the item need a world; the
 * choice of tables does not. Parsing {@code crate_drops} is covered by {@code CrateDropsParseTest}.
 */
class RewardCrateDropsTest {

    private static final RewardTable.Mobs ZOMBIES = mobs("minecraft:zombie");
    private static final RewardTable.Mobs COWS = mobs("minecraft:cow");

    private static RewardTable.Mobs mobs(String id) {
        return new RewardTable.Mobs(List.of(), Set.of(Identifier.parse(id)));
    }

    private static RewardTable table(String path, RewardTable.@Nullable CrateDrops drops) {
        return new RewardTable(Identifier.fromNamespaceAndPath("test", path), Component.literal(path), null, false, List.of(), drops);
    }

    private static List<String> paths(List<RewardTable> tables) {
        return tables.stream().map(table -> table.id().getPath()).toList();
    }

    @Test
    void onlyTablesThatOptInAndAllowTheMobDrop() {
        List<RewardTable> tables = List.of(
                table("no_drops", null),
                table("zombies", new RewardTable.CrateDrops(1, ZOMBIES, RewardTable.Mobs.NONE)),
                table("any_mob", new RewardTable.CrateDrops(1, RewardTable.Mobs.NONE, RewardTable.Mobs.NONE)),
                table("not_cows", new RewardTable.CrateDrops(1, RewardTable.Mobs.NONE, COWS)),
                table("cows", new RewardTable.CrateDrops(1, COWS, RewardTable.Mobs.NONE)));
        RandomSource random = RandomSource.create(1L);

        assertEquals(List.of("zombies", "any_mob", "not_cows"), paths(RewardCrateDrops.drops(tables, EntityTypes.ZOMBIE, random)));
        assertEquals(List.of("any_mob", "cows"), paths(RewardCrateDrops.drops(tables, EntityTypes.COW, random)));
        assertEquals(List.of("any_mob", "not_cows"), paths(RewardCrateDrops.drops(tables, EntityTypes.PIG, random)));
        assertTrue(RewardCrateDrops.drops(List.of(table("no_drops", null)), EntityTypes.ZOMBIE, random).isEmpty());
    }

    @Test
    void eachTableRollsItsOwnChance() {
        RewardTable rare = table("rare", new RewardTable.CrateDrops(0.1F, RewardTable.Mobs.NONE, RewardTable.Mobs.NONE));
        RewardTable common = table("common", new RewardTable.CrateDrops(0.75F, RewardTable.Mobs.NONE, RewardTable.Mobs.NONE));
        RandomSource random = RandomSource.create(42L);
        int rareDrops = 0;
        int commonDrops = 0;
        for (int kill = 0; kill < 4000; kill++) {
            List<RewardTable> dropped = RewardCrateDrops.drops(List.of(rare, common), EntityTypes.ZOMBIE, random);
            rareDrops += dropped.contains(rare) ? 1 : 0;
            commonDrops += dropped.contains(common) ? 1 : 0;
        }
        assertTrue(rareDrops > 300 && rareDrops < 500, "about a tenth of the kills, got " + rareDrops);
        assertTrue(commonDrops > 2850 && commonDrops < 3150, "about three quarters of the kills, got " + commonDrops);
    }

    @Test
    void tablesThatDoNotDropFromTheMobDoNotRoll() {
        RewardTable half = table("half", new RewardTable.CrateDrops(0.5F, RewardTable.Mobs.NONE, RewardTable.Mobs.NONE));
        RewardTable cowsOnly = table("cows", new RewardTable.CrateDrops(0.5F, COWS, RewardTable.Mobs.NONE));
        RandomSource withCows = RandomSource.create(7L);
        RandomSource alone = RandomSource.create(7L);
        for (int kill = 0; kill < 50; kill++) {
            assertEquals(RewardCrateDrops.drops(List.of(half), EntityTypes.ZOMBIE, alone),
                    RewardCrateDrops.drops(List.of(cowsOnly, half, table("plain", null)), EntityTypes.ZOMBIE, withCows),
                    "The cow table takes no roll from a zombie kill, kill " + kill);
        }
    }
}
