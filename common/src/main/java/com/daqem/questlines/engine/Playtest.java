package com.daqem.questlines.engine;

import com.daqem.knot.Knot;
import com.daqem.questlines.Questlines;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.integration.arc.ObjectiveProgressReward;
import com.daqem.questlines.network.ClientboundPackmakerPacket;
import com.daqem.questlines.network.ServerboundPackmakerPacket.PlaytestOp;
import com.daqem.questlines.progress.PlayerQuestData;
import com.daqem.questlines.progress.ProgressStorage;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Playtest mode ("view as player", FEATURES.md §7.5): an editor plays the live book on a sandboxed copy of their
 * progress. While a player playtests, {@link QuestEngine#data} hands out the sandbox instead of their stored record,
 * and team or server quests resolve to sandbox copies of their shared holders, so nothing the engine does in the
 * meantime can reach real progress.
 *
 * <p>Real progress is never swapped out or written: the sandbox lives in memory only, and player saves always store
 * the real record (see {@link #realData}). Leaving playtest, logging out, a server stop or a crash simply drops the
 * sandbox, so real progress is exactly what it was. Rewards, {@code on_complete} actions and the Arc completion event
 * are skipped while playtesting, sandboxed progress is never shared with teammates, and quest statistics ignore it.</p>
 */
public final class Playtest {

    /** A sandboxed progress copy: the player's own data and lazily copied shared holders by holder key. */
    public static final class Sandbox {
        private final PlayerQuestData data;
        private final Map<String, PlayerQuestData> holders = new HashMap<>();
        private final boolean fresh;

        private Sandbox(PlayerQuestData data, boolean fresh) {
            this.data = data;
            this.fresh = fresh;
        }

        /**
         * A sandbox for {@code real}: a deep copy, or empty progress when {@code fresh}. The reward inbox is never
         * copied, so collecting it in playtest cannot duplicate real items.
         */
        public static Sandbox of(PlayerQuestData real, boolean fresh) {
            PlayerQuestData copy = fresh ? new PlayerQuestData() : real.copy();
            copy.inbox().clear();
            copy.setReceivedBook(real.receivedBook());
            copy.setTeam(real.team());
            return new Sandbox(copy, fresh);
        }

        public PlayerQuestData data() {
            return data;
        }

        public boolean fresh() {
            return fresh;
        }

        /** The sandbox copy of a shared holder; the real one is only read, the first time it is needed. */
        public PlayerQuestData holder(String key, Supplier<Optional<PlayerQuestData>> real) {
            return holders.computeIfAbsent(key, k -> fresh ? new PlayerQuestData() : real.get().map(PlayerQuestData::copy).orElseGet(PlayerQuestData::new));
        }
    }

    private static final Map<UUID, Sandbox> SESSIONS = new HashMap<>();

    private Playtest() {
    }

    public static boolean active(ServerPlayer player) {
        return !SESSIONS.isEmpty() && SESSIONS.containsKey(player.getUUID());
    }

    public static @Nullable Sandbox sandbox(ServerPlayer player) {
        return SESSIONS.isEmpty() ? null : SESSIONS.get(player.getUUID());
    }

    /** The player's stored progress, even while they playtest. Saves use this, never {@link QuestEngine#data}. */
    public static PlayerQuestData realData(ServerPlayer player) {
        return ProgressStorage.get(player);
    }

    /** Starts playtesting on a copy of the player's progress, or on empty progress. Returns false if already active. */
    public static boolean start(ServerPlayer player, boolean fresh) {
        if (active(player)) {
            return false;
        }
        SESSIONS.put(player.getUUID(), Sandbox.of(realData(player), fresh));
        ObjectiveProgressReward.clearPlayer(player.getUUID());
        Questlines.API.LOGGER.info("{} started playtesting the quest book ({})", player.getScoreboardName(), fresh ? "fresh" : "copy");
        sendState(player);
        QuestEngine.refresh(player);
        return true;
    }

    /** Leaves playtest and shows real progress again. Returns false if the player was not playtesting. */
    public static boolean stop(ServerPlayer player) {
        if (SESSIONS.remove(player.getUUID()) == null) {
            return false;
        }
        ObjectiveProgressReward.clearPlayer(player.getUUID());
        sendState(player);
        QuestEngine.refresh(player);
        return true;
    }

    /** Drops a leaving player's sandbox without any sync. */
    public static void disconnected(ServerPlayer player) {
        SESSIONS.remove(player.getUUID());
    }

    public static void clear() {
        SESSIONS.clear();
    }

    public static void sendState(ServerPlayer player) {
        if (player.connection != null) {
            Knot.NETWORKING.sendToPlayer(player, new ClientboundPackmakerPacket(new ClientboundPackmakerPacket.PlaytestState(active(player))));
        }
    }

    /** Tells a playtesting player that a quest's rewards were skipped. */
    static void rewardsSkipped(ServerPlayer player, Quest quest) {
        player.sendOverlayMessage(Component.translatableWithFallback("questlines.playtest.rewards_skipped",
                "Playtest: rewards of %s were not given", quest.title()));
    }

    /**
     * Runs a playtest control from the book: start (on a copy of the player's progress) or stop playtesting, or, only
     * while playtesting, reset all progress or unlock, complete or reset a quest or set an objective's count. Returns
     * whether anything changed.
     */
    public static boolean control(ServerPlayer player, PlaytestOp op, @Nullable Identifier questId, String objective, int value) {
        return switch (op) {
            case START -> start(player, false);
            case STOP -> stop(player);
            case RESET_ALL -> {
                if (!active(player)) {
                    yield false;
                }
                AdminChanges.resetAll(player);
                yield true;
            }
            case UNLOCK, COMPLETE, RESET, PROGRESS -> {
                Quest quest = questId == null || !active(player) ? null : QuestBook.get().quest(questId);
                yield quest != null && questControl(player, op, quest, objective, value);
            }
        };
    }

    private static boolean questControl(ServerPlayer player, PlaytestOp op, Quest quest, String objective, int value) {
        return switch (op) {
            case COMPLETE -> AdminChanges.forceComplete(player, quest.id());
            case RESET -> AdminChanges.reset(player, quest.id());
            case UNLOCK -> AdminChanges.forceUnlock(player, quest.id());
            case PROGRESS -> !objective.isEmpty() && AdminChanges.setProgress(player, quest.id(), objective, value);
            // Not controls of one quest; see control.
            case START, STOP, RESET_ALL -> false;
        };
    }
}
