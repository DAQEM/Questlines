package com.daqem.questlines.api;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import org.jetbrains.annotations.Nullable;

/**
 * Tells Questlines which team a player belongs to, for quests with {@code scope: team}. Questlines ships a built-in
 * party system ({@code party}) and vanilla scoreboard teams ({@code scoreboard}); other mods register adapters with
 * {@link QuestlinesApi#registerTeamProvider}. The server config picks one by name, or {@code auto} to use the first
 * provider that knows the player.
 *
 * <p>Called often on the server thread, so keep it cheap.
 */
@FunctionalInterface
public interface TeamProvider {

    /**
     * A stable id for the player's team, or {@code null} when the player has none (team quests then use the player's
     * own progress). Ids only need to be unique within this provider; Questlines prefixes them with the provider name.
     * An exception is passed on to whatever asked: there is no safe answer to fall back on, since any other team
     * would move the player's team quest progress.
     */
    @Nullable String team(ServerPlayer player);

    /**
     * The team of a player who may be offline, for read-only views such as the admin book. Must not change any
     * state. The default answers {@link Lookup#UNKNOWN}: the provider can only tell for online players, and views say
     * so instead of guessing. An exception is logged and also counts as {@link Lookup#UNKNOWN}.
     */
    default Lookup offlineTeam(MinecraftServer server, NameAndId player) {
        return Lookup.UNKNOWN;
    }

    /**
     * The answer of {@link #offlineTeam}: whether the provider could tell, and the team id (same form as
     * {@link #team}) or {@code null} for no team.
     */
    record Lookup(boolean known, @Nullable String team) {

        /** The provider cannot tell without the player online. */
        public static final Lookup UNKNOWN = new Lookup(false, null);
        /** The player has no team in this provider. */
        public static final Lookup NO_TEAM = new Lookup(true, null);

        public static Lookup of(@Nullable String team) {
            return team == null ? NO_TEAM : new Lookup(true, team);
        }
    }
}
