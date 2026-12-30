package com.daqem.questlines.progress;

import com.daqem.knot.api.data.WorldData;
import com.daqem.questlines.Questlines;
import com.mojang.serialization.Codec;
import net.minecraft.server.MinecraftServer;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/**
 * Progress of team and server scoped quests in world data ({@code <world>/data/questlines/shared_progress.dat}), one
 * {@link PlayerQuestData} holder per key: {@link #SERVER} or {@code team/<team id>}. Holders of disbanded teams are
 * kept, so re-forming a team or a provider hiccup loses nothing.
 */
public final class SharedProgress {

    /** The holder key of server scoped quests. */
    public static final String SERVER = "server";

    private static final Codec<Map<String, PlayerQuestData>> CODEC =
            Codec.unboundedMap(Codec.STRING, PlayerQuestData.CODEC).xmap(HashMap::new, Function.identity());

    /** Holds the key so unit tests can use the rest of the class without a running Knot. */
    private static final class Storage {
        static final WorldData<Map<String, PlayerQuestData>> HOLDERS =
                new WorldData<>(Questlines.API.getId("shared_progress"), CODEC, HashMap::new);
    }

    private SharedProgress() {
    }

    /** The holder for {@code key}, created and stored if missing. */
    public static PlayerQuestData holder(MinecraftServer server, String key) {
        Map<String, PlayerQuestData> holders = Storage.HOLDERS.get(server);
        PlayerQuestData holder = holders.get(key);
        if (holder == null) {
            Map<String, PlayerQuestData> copy = new HashMap<>(holders);
            holder = new PlayerQuestData();
            copy.put(key, holder);
            Storage.HOLDERS.set(server, copy);
        }
        return holder;
    }

    public static Optional<PlayerQuestData> find(MinecraftServer server, String key) {
        return Optional.ofNullable(Storage.HOLDERS.get(server).get(key));
    }

    /** Keys of every stored holder, for admin command suggestions. */
    public static Set<String> keys(MinecraftServer server) {
        return Set.copyOf(Storage.HOLDERS.get(server).keySet());
    }

    /** Call after changing a holder in place. */
    public static void markDirty(MinecraftServer server) {
        Storage.HOLDERS.markDirty(server);
    }

    /** The holder key for a team id from a {@link com.daqem.questlines.api.TeamProvider}. */
    public static String teamKey(String team) {
        return "team/" + team;
    }
}
