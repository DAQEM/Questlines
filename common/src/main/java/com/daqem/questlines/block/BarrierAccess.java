package com.daqem.questlines.block;

import com.daqem.knot.Knot;
import com.daqem.questlines.api.QuestlinesPermissions;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.engine.QuestEngine;
import com.daqem.questlines.engine.QuestStates;
import com.daqem.questlines.engine.Stages;
import com.daqem.questlines.network.ClientboundWorldBlocksPacket;
import com.daqem.questlines.progress.PlayerQuestData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Who may walk through Quest Barriers. The server checks each player's barrier requirements every few ticks and sends
 * the result to the player; both sides then decide collisions from that same result, so the client's movement
 * prediction agrees with the server.
 */
public final class BarrierAccess {

    private static final int CHECK_TICKS = 10;

    /** Requirements of every barrier loaded on the server since it started. */
    private static final Set<String> KNOWN = ConcurrentHashMap.newKeySet();
    private static final Map<UUID, State> SERVER = new HashMap<>();
    /** Players to recheck on their next tick because a new requirement appeared. */
    private static final Set<UUID> STALE = new HashSet<>();
    private static volatile State client = State.NONE;
    private static boolean knownChanged;

    /** What one player may pass, and the block switches it was computed with. */
    public record State(int disabledMask, boolean bypass, Set<String> passable) {
        static final State NONE = new State(0, false, Set.of());

        boolean canPass(@Nullable String key) {
            if (bypass) {
                return true;
            }
            if ((disabledMask & (1 << WorldBlockType.QUEST_BARRIER.ordinal())) != 0) {
                return false;
            }
            return key != null && passable.contains(key);
        }
    }

    private BarrierAccess() {
    }

    public static void init() {
        Knot.Events.Server.Tick.SERVER_PLAYER_POST.register(BarrierAccess::tick);
    }

    /** Drops what is kept for a player who left. */
    public static void forget(ServerPlayer player) {
        SERVER.remove(player.getUUID());
        STALE.remove(player.getUUID());
    }

    /** Drops everything kept for the server, when it stops. */
    public static void clear() {
        SERVER.clear();
        STALE.clear();
        KNOWN.clear();
    }

    /** Remembers a barrier's requirement so players are checked against it. */
    public static void register(@Nullable String key) {
        if (key != null && KNOWN.add(key)) {
            knownChanged = true;
        }
    }

    /** Whether the player walks through a barrier with this requirement. */
    public static boolean canPass(Player player, @Nullable String key) {
        if (player.level().isClientSide()) {
            return client.canPass(key);
        }
        State state = SERVER.get(player.getUUID());
        return state != null && state.canPass(key);
    }

    /** The barrier state the server sent to this client. */
    public static void setClient(ClientboundWorldBlocksPacket packet) {
        client = new State(packet.disabledMask(), packet.bypass(), Set.copyOf(packet.passable()));
        WorldBlockType.setClientDisabled(packet.disabledMask());
    }

    public static void clearClient() {
        client = State.NONE;
        WorldBlockType.setClientDisabled(0);
    }

    private static void tick(ServerPlayer player) {
        if (knownChanged) {
            knownChanged = false;
            STALE.addAll(SERVER.keySet());
        }
        boolean stale = STALE.remove(player.getUUID());
        if (stale || !SERVER.containsKey(player.getUUID()) || (player.tickCount + player.getId()) % CHECK_TICKS == 0) {
            update(player);
        }
    }

    /** Recomputes the player's barrier state now and sends it when it changed. */
    public static void update(ServerPlayer player) {
        State state = compute(player);
        State previous = SERVER.put(player.getUUID(), state);
        if (!state.equals(previous) && player.connection != null) {
            List<String> passable = new ArrayList<>(state.passable());
            Knot.NETWORKING.sendToPlayer(player, new ClientboundWorldBlocksPacket(state.disabledMask(), state.bypass(), passable));
        }
    }

    private static State compute(ServerPlayer player) {
        boolean bypass = QuestlinesPermissions.BARRIER_BYPASS.check(player);
        Set<String> passable = new TreeSet<>();
        if (!KNOWN.isEmpty()) {
            QuestBook book = QuestBook.get();
            PlayerQuestData data = QuestEngine.data(player);
            for (String key : KNOWN) {
                if (meets(player, book, data, key)) {
                    passable.add(key);
                }
            }
        }
        return new State(WorldBlockType.disabledMask(), bypass, passable);
    }

    private static boolean meets(ServerPlayer player, QuestBook book, PlayerQuestData data, String key) {
        int colon = key.indexOf(':');
        if (colon < 0) {
            return false;
        }
        String kind = key.substring(0, colon);
        String value = key.substring(colon + 1);
        if (kind.equals(WorldBlockSettings.REQUIREMENT_STAGE)) {
            return Stages.isValid(value) && Stages.has(player, value);
        }
        Identifier id = Identifier.tryParse(value);
        if (id == null) {
            return false;
        }
        Quest quest = book.quest(book.resolveQuestId(id));
        return quest != null && QuestStates.isCompleted(data, quest.id());
    }
}
