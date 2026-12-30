package com.daqem.questlines.progress;

import com.daqem.knot.api.data.PlayerAttachment;
import com.daqem.questlines.Questlines;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Quest progress in world data ({@code <world>/data/questlines/players.dat}) through Knot's {@link PlayerAttachment},
 * so it can be read for offline players. Player files hold no quest progress.
 *
 * <p>All players share one world data file. It is only marked dirty when a saved player's progress actually changed
 * (see {@link #saved}), so autosaves with idle players online do not rewrite it.
 */
public final class ProgressStorage {

    private static final PlayerAttachment<PlayerQuestData> PLAYERS =
            new PlayerAttachment<>(Questlines.API.getId("players"), PlayerQuestData.CODEC, PlayerQuestData::new);

    /** Last saved progress per online player, see {@link #saved}. */
    private static final DirtyTracker<UUID> DIRTY = new DirtyTracker<>();
    private static final Map<UUID, Boolean> LAST_SAVE_CHANGED = new HashMap<>();

    private ProgressStorage() {
    }

    public static PlayerQuestData get(ServerPlayer player) {
        return PLAYERS.get(player);
    }

    /** Progress of a possibly offline player, without creating a record. */
    public static Optional<PlayerQuestData> find(MinecraftServer server, UUID player) {
        return PLAYERS.find(server, player);
    }

    public static void set(ServerPlayer player, PlayerQuestData data) {
        PLAYERS.set(player.level().getServer(), player.getUUID(), data);
    }

    /** Deletes a player's world record; they start with fresh progress on their next login. */
    public static boolean remove(MinecraftServer server, UUID player) {
        return PLAYERS.remove(server, player);
    }

    /**
     * Records in-place changes; called when the player is saved, so the world save that follows writes them. The
     * shared file is only marked dirty when this player's progress changed since it was loaded or last saved.
     *
     * @return whether the player's progress changed
     */
    public static boolean saved(ServerPlayer player, PlayerQuestData data) {
        Tag snapshot = snapshot(player, data);
        boolean changed = snapshot == null || DIRTY.changed(player.getUUID(), snapshot);
        LAST_SAVE_CHANGED.put(player.getUUID(), changed);
        if (changed) {
            PLAYERS.markDirty(player.level().getServer());
        }
        return changed;
    }

    /** Whether the last save of a player found changed progress, or null if it was not saved yet. For tests. */
    public static @Nullable Boolean lastSaveChanged(UUID player) {
        return LAST_SAVE_CHANGED.get(player);
    }

    /** Remembers the stored progress of a player who just loaded, so an unchanged player is never rewritten. */
    public static void loaded(ServerPlayer player) {
        PLAYERS.find(player.level().getServer(), player.getUUID())
                .map(data -> snapshot(player, data))
                .ifPresent(snapshot -> DIRTY.baseline(player.getUUID(), snapshot));
    }

    /** Called when a player leaves (after their last save) and when the server stops. */
    public static void forget(ServerPlayer player) {
        DIRTY.forget(player.getUUID());
        LAST_SAVE_CHANGED.remove(player.getUUID());
    }

    public static void clearTracking() {
        DIRTY.clear();
        LAST_SAVE_CHANGED.clear();
    }

    private static @Nullable Tag snapshot(ServerPlayer player, PlayerQuestData data) {
        return PlayerQuestData.CODEC.encodeStart(player.registryAccess().createSerializationContext(NbtOps.INSTANCE), data)
                .result().orElse(null);
    }
}
