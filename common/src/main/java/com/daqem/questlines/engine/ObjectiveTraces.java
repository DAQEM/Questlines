package com.daqem.questlines.engine;

import com.daqem.arc.api.action.ActionTrace;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Time-limited ArcLib {@link ActionTrace}s for the Arc actions behind event objectives, started by
 * {@code /questlines debug}. A trace costs a map lookup per Arc event while it runs, so each one stops on its own.
 */
public final class ObjectiveTraces {

    /** How long {@code /questlines debug objective} traces an objective it reports on, in ticks. */
    public static final int DEFAULT_TICKS = 20 * 60;

    /** Game time at which each traced action of each player stops. */
    private static final Map<UUID, Map<Identifier, Long>> EXPIRY = new HashMap<>();

    private ObjectiveTraces() {
    }

    /**
     * Traces an action for a player for {@code ticks} ticks. A running trace keeps its counts and only gets the
     * later end time, so debugging twice in a row shows the events between both calls.
     *
     * @return whether a new trace was started
     */
    public static boolean start(ServerPlayer player, Identifier action, int ticks) {
        long until = player.level().getGameTime() + ticks;
        boolean running = ActionTrace.isTracing(player, action);
        if (!running) {
            ActionTrace.start(player, action);
        }
        EXPIRY.computeIfAbsent(player.getUUID(), id -> new HashMap<>()).merge(action, until, Math::max);
        return !running;
    }

    /** Ticks left of a trace started here, or 0. */
    public static long remaining(ServerPlayer player, Identifier action) {
        Map<Identifier, Long> traces = EXPIRY.get(player.getUUID());
        Long until = traces == null ? null : traces.get(action);
        return until == null ? 0 : Math.max(0, until - player.level().getGameTime());
    }

    /** Stops expired traces of a player; called every player tick. */
    public static void tick(ServerPlayer player) {
        if (EXPIRY.isEmpty()) {
            return;
        }
        Map<Identifier, Long> traces = EXPIRY.get(player.getUUID());
        if (traces == null) {
            return;
        }
        long now = player.level().getGameTime();
        traces.entrySet().removeIf(entry -> {
            if (entry.getValue() > now) {
                return false;
            }
            ActionTrace.stop(player, entry.getKey());
            return true;
        });
        if (traces.isEmpty()) {
            EXPIRY.remove(player.getUUID());
        }
    }

    /** Arc drops a player's traces when they leave; forget our end times too. */
    public static void forget(ServerPlayer player) {
        EXPIRY.remove(player.getUUID());
    }

    public static void clear() {
        EXPIRY.clear();
    }
}
