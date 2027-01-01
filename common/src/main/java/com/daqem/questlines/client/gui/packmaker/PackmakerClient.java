package com.daqem.questlines.client.gui.packmaker;

import com.daqem.questlines.network.ClientboundPackmakerPacket;
import com.daqem.questlines.network.ServerboundPackmakerPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.TreeMap;
import java.util.function.Consumer;

/**
 * Client state of the packmaker tools: whether the player playtests, the latest quest stats for the editor overlay,
 * and the pending bulk generation item request.
 */
public final class PackmakerClient {

    private static boolean playtest;
    private static boolean statsShown;
    private static ClientboundPackmakerPacket.@Nullable Stats stats;
    private static @Nullable Consumer<ClientboundPackmakerPacket.Items> itemsCallback;

    private PackmakerClient() {
    }

    public static boolean playtesting() {
        return playtest;
    }

    public static boolean statsShown() {
        return statsShown;
    }

    public static ClientboundPackmakerPacket.@Nullable Stats stats() {
        return stats;
    }

    /** Stats of one quest, or null. */
    public static ClientboundPackmakerPacket.@Nullable QuestStat stats(Identifier quest) {
        return stats == null ? null : stats.quests().get(quest);
    }

    public static void toggleStats() {
        statsShown = !statsShown;
        if (statsShown) {
            requestStats();
        }
    }

    public static void requestStats() {
        ServerboundPackmakerPacket.send(new ServerboundPackmakerPacket.FetchStats());
    }

    public static void playtest(ServerboundPackmakerPacket.PlaytestControl control) {
        ServerboundPackmakerPacket.send(control);
    }

    /** Asks for the items of a bulk generation source; {@code callback} gets the answer. */
    public static void requestItems(ServerboundPackmakerPacket.FetchItems request, Consumer<ClientboundPackmakerPacket.Items> callback) {
        itemsCallback = callback;
        ServerboundPackmakerPacket.send(request);
    }

    public static void receive(ClientboundPackmakerPacket.Response response) {
        switch (response) {
            case ClientboundPackmakerPacket.PlaytestState state -> playtest = state.active();
            case ClientboundPackmakerPacket.Stats received -> stats = received;
            case ClientboundPackmakerPacket.Items items -> {
                Consumer<ClientboundPackmakerPacket.Items> callback = itemsCallback;
                itemsCallback = null;
                if (callback != null) {
                    callback.accept(items);
                }
            }
            case ClientboundPackmakerPacket.Failed failed -> {
                var player = Minecraft.getInstance().player;
                if (player != null) {
                    player.sendOverlayMessage(Component.translatable("questlines.editor.error",
                            Component.translatable(failed.key())).withStyle(ChatFormatting.RED));
                }
            }
        }
    }

    /** Forgets everything; called when leaving a server. */
    public static void reset() {
        playtest = false;
        statsShown = false;
        stats = null;
        itemsCallback = null;
    }

    /** Play time in ticks as "45s", "4m 12s" or "2h 5m". */
    public static String duration(double ticks) {
        long seconds = Math.round(ticks / 20.0);
        if (seconds < 60) {
            return seconds + "s";
        }
        if (seconds < 3600) {
            return seconds / 60 + "m " + seconds % 60 + "s";
        }
        return seconds / 3600 + "h " + seconds % 3600 / 60 + "m";
    }

    /** Test hook: {@code playtest=…;stats=…;} plus the stats of each quest as {@code id=completed/unlocked}. */
    public static String describe() {
        StringBuilder text = new StringBuilder(";playtest=").append(playtest).append(";stats_shown=").append(statsShown).append(';');
        if (stats != null) {
            new TreeMap<>(stats.quests()).forEach((id, quest) ->
                    text.append("stat:").append(id).append('=').append(quest.completed()).append('/').append(quest.unlocked()).append(';'));
        }
        return text.toString();
    }
}
