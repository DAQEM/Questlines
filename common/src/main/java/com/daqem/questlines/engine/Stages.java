package com.daqem.questlines.engine;

import com.daqem.knot.api.data.WorldData;
import com.daqem.questlines.Questlines;
import com.daqem.questlines.api.QuestlinesEvents;
import com.daqem.questlines.book.objective.StateTrigger;
import com.mojang.serialization.Codec;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import com.daqem.questlines.team.Teams;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * Built-in stages: named flags held by a player, by a team or by the whole server. They gate quests through the
 * {@code stage} objective and the Arc condition {@code questlines:has_stage}, and are granted by the {@code stage}
 * reward. A player holds a stage if it is one of their own stages, a stage of their current team (from the active
 * {@link com.daqem.questlines.api.TeamProvider}) or a server stage.
 *
 * <p>Player stages are saved with the player's progress; server stages in {@code data/questlines/server_stages.dat}
 * and team stages, by team id, in {@code data/questlines/team_stages.dat}. A team's stages stay with the team: a
 * member who leaves no longer holds them.
 */
public final class Stages {

    /** Stage names: lowercase letters, digits and {@code _ . : / -}, at most 64 characters. */
    public static final Pattern NAME = Pattern.compile("[a-z0-9_.:/-]{1,64}");

    private static final Codec<SortedSet<String>> SET_CODEC =
            Codec.STRING.listOf().xmap(list -> Collections.unmodifiableSortedSet(new TreeSet<>(list)), List::copyOf);

    private static final Codec<Map<String, SortedSet<String>>> TEAM_CODEC =
            Codec.unboundedMap(Codec.STRING, SET_CODEC).xmap(Map::copyOf, Function.identity());

    /** Holds the world data key, so name validation works without a running game (book parsing in tests). */
    private static final class Storage {
        static final WorldData<SortedSet<String>> SERVER =
                new WorldData<>(Questlines.API.getId("server_stages"), SET_CODEC, () -> Collections.unmodifiableSortedSet(new TreeSet<>()));
        static final WorldData<Map<String, SortedSet<String>>> TEAMS =
                new WorldData<>(Questlines.API.getId("team_stages"), TEAM_CODEC, Map::of);
    }

    private Stages() {
    }

    public static boolean isValid(String stage) {
        return stage != null && NAME.matcher(stage).matches();
    }

    /** Whether the player holds the stage: personally, through their team or as a server stage. */
    public static boolean has(ServerPlayer player, String stage) {
        if (QuestEngine.data(player).stages().contains(stage) || server(player.level().getServer()).contains(stage)) {
            return true;
        }
        String team = Teams.team(player);
        return team != null && team(player.level().getServer(), team).contains(stage);
    }

    /** Stages of a team, by the team id from {@link Teams#team}. */
    public static SortedSet<String> team(MinecraftServer server, String team) {
        SortedSet<String> stages = Storage.TEAMS.get(server).get(team);
        return stages != null ? stages : Collections.emptySortedSet();
    }

    /** Stages of the player's current team, or an empty set without a team. */
    public static SortedSet<String> teamOf(ServerPlayer player) {
        String team = Teams.team(player);
        return team == null ? Collections.emptySortedSet() : team(player.level().getServer(), team);
    }

    /**
     * Adds or removes a stage of the player's team. A player without a team plays as a team of one, so the stage
     * becomes one of their own. Returns whether anything changed.
     */
    public static boolean setTeam(ServerPlayer member, String stage, boolean add) {
        requireValid(stage);
        String team = Teams.team(member);
        if (team == null) {
            return set(member, stage, add);
        }
        MinecraftServer server = member.level().getServer();
        if (team(server, team).contains(stage) == add) {
            return false;
        }
        Storage.TEAMS.update(server, old -> {
            Map<String, SortedSet<String>> copy = new HashMap<>(old);
            TreeSet<String> next = new TreeSet<>(copy.getOrDefault(team, Collections.emptySortedSet()));
            if (add) {
                next.add(stage);
            } else {
                next.remove(stage);
            }
            if (next.isEmpty()) {
                copy.remove(team);
            } else {
                copy.put(team, Collections.unmodifiableSortedSet(next));
            }
            return Map.copyOf(copy);
        });
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (team.equals(Teams.team(player))) {
                QuestEngine.changed(player, StateTrigger.STAGE);
            }
        }
        QuestlinesEvents.STAGE_CHANGED.invoker().onStageChanged(QuestlinesEvents.StageScope.TEAM, member, stage, add);
        return true;
    }

    /** The player's own stages. */
    public static Set<String> player(ServerPlayer player) {
        return Collections.unmodifiableSet(QuestEngine.data(player).stages());
    }

    /** Stages every player holds. */
    public static SortedSet<String> server(MinecraftServer server) {
        return Storage.SERVER.get(server);
    }

    /** Adds or removes one of the player's own stages. Returns whether anything changed. */
    public static boolean set(ServerPlayer player, String stage, boolean add) {
        requireValid(stage);
        Set<String> stages = QuestEngine.data(player).stages();
        if (!(add ? stages.add(stage) : stages.remove(stage))) {
            return false;
        }
        QuestEngine.changed(player, StateTrigger.STAGE);
        QuestlinesEvents.STAGE_CHANGED.invoker().onStageChanged(QuestlinesEvents.StageScope.PLAYER, player, stage, add);
        return true;
    }

    /** Adds or removes a server stage, which every player holds. Returns whether anything changed. */
    public static boolean setServer(MinecraftServer server, String stage, boolean add) {
        requireValid(stage);
        if (server(server).contains(stage) == add) {
            return false;
        }
        Storage.SERVER.update(server, old -> {
            TreeSet<String> next = new TreeSet<>(old);
            if (add) {
                next.add(stage);
            } else {
                next.remove(stage);
            }
            return Collections.unmodifiableSortedSet(next);
        });
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            QuestEngine.changed(player, StateTrigger.STAGE);
        }
        QuestlinesEvents.STAGE_CHANGED.invoker().onStageChanged(QuestlinesEvents.StageScope.SERVER, null, stage, add);
        return true;
    }

    private static void requireValid(String stage) {
        if (!isValid(stage)) {
            throw new IllegalArgumentException("Invalid stage name: " + stage);
        }
    }
}
