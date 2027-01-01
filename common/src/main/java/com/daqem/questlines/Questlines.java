package com.daqem.questlines;

import com.daqem.knot.Knot;
import com.daqem.knot.events.EventPriority;
import com.daqem.knot.events.common.entity.player.PlayerChanges;
import com.daqem.knot.translation.ServerTranslations;
import com.daqem.questlines.block.QuestlinesBlocks;
import com.daqem.questlines.book.BookTranslations;
import com.daqem.questlines.book.files.LiveBook;
import com.daqem.questlines.book.objective.StateTrigger;
import com.daqem.questlines.book.BookLoader;
import com.daqem.questlines.block.BarrierAccess;
import com.daqem.questlines.command.QuestlinesCommand;
import com.daqem.questlines.command.ShareCommand;
import com.daqem.questlines.config.QuestlinesServerConfig;
import com.daqem.questlines.editor.EditorServer;
import com.daqem.knot.events.EventResult;
import com.daqem.questlines.book.QuestTiming;
import com.daqem.questlines.admin.AdminViews;
import com.daqem.questlines.engine.ObjectiveTraces;
import com.daqem.questlines.engine.Playtest;
import com.daqem.questlines.engine.QuestEngine;
import com.daqem.questlines.engine.QuestStatistics;
import com.daqem.questlines.engine.RewardInbox;
import com.daqem.questlines.engine.ArcHolderSync;
import com.daqem.questlines.importer.ImportService;
import com.daqem.questlines.team.Parties;
import com.daqem.questlines.integration.arc.QuestlinesArc;
import com.daqem.questlines.integration.itemrestrictions.ItemRestrictionsCompat;
import com.daqem.questlines.integration.placeholders.PlaceholdersCompat;
import com.daqem.questlines.integration.opac.OpacCompat;
import com.daqem.questlines.item.QuestlinesItems;
import com.daqem.questlines.network.QuestlinesNetworking;
import com.daqem.questlines.progress.PlayerQuestData;
import com.daqem.questlines.progress.ProgressStorage;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class Questlines {
    public static final String MOD_ID = "questlines";
    public static final Knot API = new Knot(MOD_ID);

    private static final Set<UUID> PENDING_BOOK_RESTORE = ConcurrentHashMap.newKeySet();

    public static void init() {
        initModules();
        registerProgressStorage();
        registerFirstJoinBook();
        registerBookSync();
        registerQuit();
        registerDeathAndRespawn();
        registerReload();
        registerStart();
        registerStop();
        registerTicks();
        registerStateTriggers();
        registerCommands();
    }

    /** Config, content, integrations and the systems that keep their own state; then the book as reloadable data. */
    private static void initModules() {
        QuestlinesServerConfig.ensureLoaded();
        QuestlinesBlocks.init();
        QuestlinesItems.init();
        QuestlinesArc.ensureRegistered();
        ItemRestrictionsCompat.init();
        PlaceholdersCompat.init();
        OpacCompat.init();
        QuestStatistics.init();
        QuestlinesNetworking.init();
        Knot.RELOAD_REGISTRY.registerData(API.getId("book"), BookLoader::new);
    }

    /** Progress lives in world data only; the player file events just track whether it changed. */
    private static void registerProgressStorage() {
        Knot.Events.Player.LOAD_DATA.register((player, input) -> ProgressStorage.loaded(player));
        Knot.Events.Player.SAVE_DATA.register((player, output) -> {
            // Always the stored record: a playtest sandbox must never reach the world or the player file.
            PlayerQuestData data = Playtest.realData(player);
            data.cleanUp();
            ProgressStorage.saved(player, data);
        });
    }

    private static void registerFirstJoinBook() {
        Knot.Events.Player.PLAYER_JOIN.register(player -> {
            if (QuestlinesServerConfig.GIVE_BOOK_ON_FIRST_JOIN.get()) {
                PlayerQuestData data = QuestEngine.data(player);
                if (!data.receivedBook()) {
                    data.setReceivedBook(true);
                    RewardInbox.give(player, new ItemStack(QuestlinesItems.QUEST_BOOK.get()));
                }
            }
        });
    }

    private static void registerBookSync() {
        // The book's translations go to clients through Knot, which sends them on DATA_SYNC when they changed.
        ServerTranslations.register(API.getId("book"),
                () -> BookTranslations.current().languages());
        // The book view goes out with the other server data: once while the player joins and for every online player
        // after a resource reload, when the reloaded book is already in place.
        Knot.Events.Server.DATA_SYNC.register((player, joined) -> {
            ImportService.joined(player);
            QuestEngine.refresh(player);
        });
    }

    private static void registerQuit() {
        Knot.Events.Player.PLAYER_QUIT.register(player -> {
            EditorServer.disconnected(player);
            ObjectiveTraces.forget(player);
            AdminViews.forget(player);
            BarrierAccess.forget(player);
            ShareCommand.forget(player.getUUID());
            PENDING_BOOK_RESTORE.remove(player.getUUID());
            // Logging out ends playtest: the sandbox is dropped and the logout applies to real progress.
            BarrierAccess.forget(player);
            ShareCommand.forget(player.getUUID());
            Playtest.disconnected(player);
            QuestEngine.fail(player, QuestTiming.FailTrigger.LOGOUT);
            QuestEngine.forget(player);
            // A logout failure may change progress after the player's last save; mark it so the world save keeps it.
            try {
                ProgressStorage.saved(player, QuestEngine.data(player));
            } catch (IllegalStateException closed) {
                // World storage is already closed while the server stops; the final player save covered it.
            }
            ProgressStorage.forget(player);
        });
    }

    /** Death fails quests and may keep the quest book, which comes back with the respawned player. */
    private static void registerDeathAndRespawn() {
        Knot.Events.Entity.PLAYER_DEATH.register((player, source) -> {
            QuestEngine.fail(player, QuestTiming.FailTrigger.DEATH);
            return EventResult.PASS;
        });
        Knot.Events.Item.PLAYER_DEATH_DROP.register((player, itemEntity) -> {
            if (QuestlinesServerConfig.KEEP_BOOK_ON_DEATH.get() && itemEntity.getItem().is(QuestlinesItems.QUEST_BOOK.get())) {
                itemEntity.discard();
                PENDING_BOOK_RESTORE.add(player.getUUID());
            }
        });
        Knot.Events.Player.PLAYER_CLONE.register((oldPlayer, newPlayer, wasDeath) -> {
            if (wasDeath && PENDING_BOOK_RESTORE.remove(newPlayer.getUUID())) {
                RewardInbox.give(newPlayer, new ItemStack(QuestlinesItems.QUEST_BOOK.get()));
            }
            ArcHolderSync.rebuild(newPlayer);
        });
    }

    /**
     * Arc rebuilds every player's action holders at the end of a reload, after DATA_SYNC on some loaders, and keeps our
     * holder with actions of the old book. Rebuilding it must run after Arc.
     */
    private static void registerReload() {
        Knot.Events.Server.RELOAD_SYNC_PLAYERS.register((playerList, players) -> {
            for (ServerPlayer player : players) {
                ArcHolderSync.rebuild(player);
            }
        }, EventPriority.LOWEST);
    }

    private static void registerStart() {
        Knot.Events.Server.LIFECYCLE_STARTING.register(EditorServer::started);
        // Open editor drafts are rebased onto every newly loaded book.
        LiveBook.listen(EditorServer::loaded);
    }

    private static void registerStop() {
        Knot.Events.Server.LIFECYCLE_STOPPED.register(server -> {
            PENDING_BOOK_RESTORE.clear();
            Parties.clearInvites();
            Playtest.clear();
            QuestStatistics.clear();
            QuestEngine.clear();
            ProgressStorage.clearTracking();
            ObjectiveTraces.clear();
            AdminViews.clear();
            BarrierAccess.clear();
            ShareCommand.clear();
            LiveBook.clear();
            EditorServer.stopped();
        });
    }

    private static void registerTicks() {
        Knot.Events.Server.Tick.SERVER_PLAYER_POST.register(QuestEngine::tick);
        Knot.Events.Server.Tick.SERVER_LEVEL_POST.register(EditorServer::tick);
        Knot.Events.Server.Tick.SERVER_PLAYER_POST.register(ObjectiveTraces::tick);
        Knot.Events.Tick.SERVER_POST.register(AdminViews::tick);
    }

    /** State objectives are re-checked when something they depend on changes instead of on every poll. */
    private static void registerStateTriggers() {
        PlayerChanges.INVENTORY_CHANGED.register((player, slots) -> QuestEngine.changed(player, StateTrigger.INVENTORY));
        PlayerChanges.STAT_CHANGED.register((player, stat, before, after) -> QuestEngine.changed(player, StateTrigger.STAT));
        PlayerChanges.XP_CHANGED.register((player, before, after) -> QuestEngine.changed(player, StateTrigger.EXPERIENCE));
        PlayerChanges.BIOME_CHANGED.register((player, before, after) -> QuestEngine.changed(player, StateTrigger.LOCATION));
        PlayerChanges.STRUCTURE_CHANGED.register((player, before, after) -> QuestEngine.changed(player, StateTrigger.LOCATION));
    }

    private static void registerCommands() {
        Knot.Events.Server.COMMAND_REGISTER.register((dispatcher, context, selection) -> QuestlinesCommand.register(dispatcher));
    }
}
