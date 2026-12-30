package com.daqem.questlines.engine;

import com.daqem.questlines.book.ProgressScope;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.progress.PlayerQuestData;
import com.daqem.questlines.progress.SharedProgress;
import com.daqem.questlines.team.Teams;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

/**
 * Finds where one player's team and server scoped quests keep their progress: the server's holder, or the holder of
 * the team the player is linked to, which is looked up once. Each {@link QuestEngine#data} view has its own.
 */
final class SharedHolders implements PlayerQuestData.Shared {

    private final ServerPlayer player;
    private final Playtest.@Nullable Sandbox sandbox;
    private final @Nullable MinecraftServer server;
    private final QuestBook book;
    private @Nullable String team;
    private boolean resolved;

    SharedHolders(ServerPlayer player, Playtest.@Nullable Sandbox sandbox) {
        this.player = player;
        this.sandbox = sandbox;
        this.server = player.level().getServer();
        this.book = QuestBook.get();
    }

    @Override
    public @Nullable PlayerQuestData holder(Identifier id) {
        Quest quest = book.quest(id);
        if (server == null || quest == null || !quest.scope().isShared()) {
            return null;
        }
        if (quest.scope() == ProgressScope.SERVER) {
            return holder(server, SharedProgress.SERVER);
        }
        if (!resolved) {
            team = Teams.linkedTeam(player);
            resolved = true;
        }
        return team == null ? null : holder(server, SharedProgress.teamKey(team));
    }

    private PlayerQuestData holder(MinecraftServer server, String key) {
        // While playtesting, shared quests use sandbox copies of their holders.
        return sandbox != null ? sandbox.holder(key, () -> SharedProgress.find(server, key)) : SharedProgress.holder(server, key);
    }
}
