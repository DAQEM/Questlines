package com.daqem.questlines.client.data;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.file.Path;

/**
 * Binds {@link SeenQuests} to the current server and player. The file lives in the game directory under
 * {@code questlines/seen/<server>/<player uuid>.json}; singleplayer worlds use {@code local_<world folder>}.
 */
public final class SeenTracker {

    private static final SeenQuests SEEN = new SeenQuests();

    private SeenTracker() {
    }

    /** The seen state of the current server, loading it on first use after joining. */
    public static SeenQuests get() {
        if (SEEN.file() == null) {
            Minecraft minecraft = Minecraft.getInstance();
            // No client instance outside the game, such as in unit tests: keep the seen state in memory.
            if (minecraft != null && minecraft.player != null) {
                SEEN.load(file(minecraft));
            }
        }
        return SEEN;
    }

    /** Called whenever the book or progress changes, to drop quests that left the stage they were seen in. */
    public static void onDataChanged() {
        if (ClientQuestData.allQuests().isEmpty() || ClientAdminView.active()) {
            return;
        }
        get().prune(ClientQuestData::quest, ClientQuestData::state);
    }

    /** Commits this visit's views and writes the file; called when the book closes. */
    public static void commitAndSave() {
        SEEN.commit();
        SEEN.save();
    }

    /** Saves and forgets the current server; called on disconnect. */
    public static void reset() {
        commitAndSave();
        SEEN.clear();
    }

    static Path file(Minecraft minecraft) {
        String server;
        IntegratedServer local = minecraft.getSingleplayerServer();
        ServerData data = minecraft.getCurrentServer();
        if (local != null) {
            Path world = local.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
            server = "local_" + (world.getFileName() == null ? "world" : world.getFileName().toString());
        } else if (data != null) {
            server = data.ip;
        } else {
            server = "unknown";
        }
        String player = minecraft.player != null ? minecraft.player.getUUID().toString() : "unknown";
        return minecraft.gameDirectory.toPath().resolve("questlines").resolve("seen")
                .resolve(SeenQuests.sanitize(server)).resolve(player + ".json");
    }
}
