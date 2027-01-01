package com.daqem.questlines.test;

import com.daqem.knot.Knot;
import com.daqem.knot.api.platform.Platform;
import com.daqem.knot.events.EventResult;
import com.daqem.questlines.api.QuestlinesEvents;
import com.daqem.questlines.test.client.TestModClient;
import com.daqem.questlines.test.command.QuestlinesTestCommand;
import com.mojang.logging.LogUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

public class TestMod {
    public static final String MOD_ID = "questlines_test";
    public static final Logger LOGGER = LogUtils.getLogger();

    public static final AtomicInteger UNLOCKED_COUNT = new AtomicInteger();
    public static final AtomicInteger PROGRESSED_COUNT = new AtomicInteger();
    public static final AtomicInteger COMPLETED_COUNT = new AtomicInteger();
    public static final AtomicInteger CLAIMED_COUNT = new AtomicInteger();
    public static final AtomicInteger RESET_COUNT = new AtomicInteger();
    public static final AtomicInteger RELOADED_COUNT = new AtomicInteger();
    public static final AtomicInteger CUSTOM_REWARD_COUNT = new AtomicInteger();
    public static final AtomicBoolean CANCEL_NEXT_CLAIM = new AtomicBoolean();

    /** Permission node decisions per player, answered by the Fabric test hook in place of a permission mod. */
    public static final Map<UUID, Map<String, Boolean>> PERMISSIONS = new ConcurrentHashMap<>();

    public static @Nullable Boolean permission(UUID player, String node) {
        var nodes = PERMISSIONS.get(player);
        return nodes == null ? null : nodes.get(node);
    }

    /** Player names seen this session, so tests can address offline players' stored progress. */
    public static final Map<String, UUID> KNOWN_PLAYERS = new ConcurrentHashMap<>();

    public static void init() {
        Knot.Events.Player.PLAYER_JOIN.register(player -> KNOWN_PLAYERS.put(player.getScoreboardName(), player.getUUID()));
        Knot.Events.Server.COMMAND_REGISTER.register((dispatcher, context, selection) -> QuestlinesTestCommand.register(dispatcher));
        // Client-only state dump for UI tests; the class is never loaded on a dedicated server.
        Platform.INFO.executeOnPhysicalClient(() -> TestModClient::init);

        QuestlinesEvents.QUEST_UNLOCKED.register((player, quest) -> UNLOCKED_COUNT.incrementAndGet());
        QuestlinesEvents.QUEST_PROGRESSING.register((player, quest, objective, previous, next) -> {
            PROGRESSED_COUNT.incrementAndGet();
            return EventResult.PASS;
        });
        QuestlinesEvents.QUEST_COMPLETED.register((player, quest) -> COMPLETED_COUNT.incrementAndGet());
        QuestlinesEvents.QUEST_CLAIMING.register((player, quest) ->
                CANCEL_NEXT_CLAIM.compareAndSet(true, false) ? EventResult.INTERRUPT_FALSE : EventResult.PASS);
        QuestlinesEvents.QUEST_CLAIMED.register((player, quest) -> CLAIMED_COUNT.incrementAndGet());
        QuestlinesEvents.QUEST_RESET.register((player, quest) -> RESET_COUNT.incrementAndGet());
        QuestlinesEvents.BOOK_RELOADED.register(book -> RELOADED_COUNT.incrementAndGet());
        QuestlinesEvents.CUSTOM_REWARD.register((player, rewardId, data) -> {
            CUSTOM_REWARD_COUNT.incrementAndGet();
            player.sendSystemMessage(Component.literal("[Questlines Test] Custom reward fired: " + rewardId + " " + data));
        });
    }

    public static void resetEventCounters() {
        UNLOCKED_COUNT.set(0);
        PROGRESSED_COUNT.set(0);
        COMPLETED_COUNT.set(0);
        CLAIMED_COUNT.set(0);
        RESET_COUNT.set(0);
        CUSTOM_REWARD_COUNT.set(0);
        CANCEL_NEXT_CLAIM.set(false);
    }

    public static Identifier getId(String id) {
        return Identifier.fromNamespaceAndPath(MOD_ID, id);
    }

    public static MutableComponent translatable(String str) {
        return Component.translatable(MOD_ID + "." + str);
    }

    public static MutableComponent translatable(String str, Object... objects) {
        return Component.translatable(MOD_ID + "." + str, objects);
    }

    public static MutableComponent literal(String str) {
        return Component.literal(str);
    }
}
