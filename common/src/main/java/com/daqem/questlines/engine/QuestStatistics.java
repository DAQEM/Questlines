package com.daqem.questlines.engine;

import com.daqem.knot.api.data.WorldData;
import com.daqem.questlines.Questlines;
import com.daqem.questlines.api.QuestlinesEvents;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.config.QuestlinesServerConfig;
import com.daqem.questlines.progress.PlayerQuestData;
import com.daqem.questlines.progress.QuestStats;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import org.jetbrains.annotations.Nullable;


/**
 * Collects {@link QuestStats} in world data ({@code <world>/data/questlines/quest_stats.dat}) for the editor's stats
 * overlay: unlocks when a quest becomes available to a player (unlock events and every full refresh), completions
 * from the engine. On by default; {@code stats.collect} in the server config turns collection off. Stats never leave
 * the server except to editors, and playtest progress is ignored.
 */
public final class QuestStatistics {

    /** Holds the key so unit tests can use the rest of the class without a running Knot. */
    private static final class Storage {
        static final WorldData<QuestStats> STATS = new WorldData<>(Questlines.API.getId("quest_stats"), QuestStats.CODEC, QuestStats::new);
    }

    /** The book whose aliases were last applied to the stored stats. */
    private static @Nullable QuestBook migratedFor;

    private QuestStatistics() {
    }

    /** Starts counting unlocks; completions are recorded by the engine as they happen. */
    public static void init() {
        QuestlinesEvents.QUEST_UNLOCKED.register(QuestStatistics::unlocked);
    }

    public static boolean enabled() {
        return QuestlinesServerConfig.COLLECT_STATS.get();
    }

    private static boolean collects(ServerPlayer player) {
        return enabled() && !Playtest.active(player) && player.level().getServer() != null;
    }

    private static int playTime(ServerPlayer player) {
        return player.getStats().getValue(Stats.CUSTOM.get(Stats.PLAY_TIME));
    }

    /** The stored stats with the current book's aliases applied. */
    public static QuestStats stats(MinecraftServer server) {
        QuestStats stats = Storage.STATS.get(server);
        QuestBook book = QuestBook.get();
        if (book != migratedFor) {
            migratedFor = book;
            if (stats.migrateAliases(book.aliases())) {
                Storage.STATS.markDirty(server);
            }
        }
        return stats;
    }

    public static void clear() {
        migratedFor = null;
    }

    private static void unlocked(ServerPlayer player, Quest quest) {
        if (!collects(player)) {
            return;
        }
        MinecraftServer server = player.level().getServer();
        PlayerQuestData data = QuestEngine.data(player);
        if (data.get(quest.id()).completions() == 0 && stats(server).unlocked(player.getUUID(), quest.id(), playTime(player))) {
            Storage.STATS.markDirty(server);
        }
    }

    /**
     * Records unlocked quests the player has never completed and that have no unlock yet: quests open from the start
     * and progress from before stats were collected. Called after every full refresh.
     */
    static void seen(ServerPlayer player, QuestBook book, PlayerQuestData data) {
        if (!collects(player)) {
            return;
        }
        MinecraftServer server = player.level().getServer();
        QuestStats stats = stats(server);
        int playTime = playTime(player);
        boolean changed = false;
        for (Quest quest : book.quests()) {
            if (!stats.isPending(player.getUUID(), quest.id()) && data.get(quest.id()).completions() == 0
                    && QuestStates.isUnlocked(book, data, quest)) {
                changed |= stats.unlocked(player.getUUID(), quest.id(), playTime);
            }
        }
        if (changed) {
            Storage.STATS.markDirty(server);
        }
    }

    /**
     * Quests are about to be reset for a player by an admin (or the API). Called before the progress is cleared, so
     * quests the player had completed keep the player counted once: see {@link QuestStats}.
     */
    static void beforeReset(ServerPlayer player, PlayerQuestData data, Iterable<Quest> quests) {
        if (!collects(player)) {
            return;
        }
        MinecraftServer server = player.level().getServer();
        QuestStats stats = stats(server);
        boolean changed = false;
        for (Quest quest : quests) {
            changed |= stats.reset(player.getUUID(), quest.id(), data.get(quest.id()).completions() > 0);
        }
        if (changed) {
            Storage.STATS.markDirty(server);
        }
    }

    /** A quest was completed; {@code completions} is the count including this completion. */
    static void completed(ServerPlayer player, Quest quest, int completions) {
        if (!collects(player)) {
            return;
        }
        MinecraftServer server = player.level().getServer();
        stats(server).completed(player.getUUID(), quest.id(), playTime(player), completions <= 1);
        Storage.STATS.markDirty(server);
    }
}
