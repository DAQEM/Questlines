package com.daqem.questlines.admin;

import com.daqem.knot.Knot;
import com.daqem.questlines.api.QuestlinesPermissions;
import com.daqem.questlines.book.ProgressScope;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.engine.BookViews;
import com.daqem.questlines.engine.QuestEngine;
import com.daqem.questlines.engine.AdminChanges;
import com.daqem.questlines.engine.QuestRewards;
import com.daqem.questlines.network.ClientboundAdminViewPacket;
import com.daqem.questlines.network.ClientboundAdminViewPacket.TeamStatus;
import com.daqem.questlines.network.ServerboundAdminPacket;
import com.daqem.questlines.network.view.BookView;
import com.daqem.questlines.progress.PlayerQuestData;
import com.daqem.questlines.progress.ProgressStorage;
import com.daqem.questlines.progress.SharedProgress;
import com.daqem.questlines.team.Teams;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * The admin screen on the server: sends an admin the book as another player or a team sees it and carries out the
 * actions of the screen. Targets are {@code player:<uuid>} or {@code team:<shared holder key>}. Offline players and
 * teams can be browsed; actions need the player online, since they run through {@link QuestEngine} like the progress
 * and lock commands do. Open views follow the target's progress once a second.
 *
 * <p>An offline player's team quests show the progress of the team they are linked to: the team stored in their
 * {@link PlayerQuestData#team()} at the last team check, checked against the team providers that can answer for
 * offline players (built-in parties, scoreboard teams, Open Parties and Claims). Resolving never creates or changes
 * stored data. When a provider cannot answer, the view says so rather than guessing.</p>
 */
public final class AdminViews {

    public static final String PLAYER_PREFIX = "player:";
    public static final String TEAM_PREFIX = "team:";
    private static final int REFRESH_TICKS = 20;

    private static final class Session {
        final String target;
        @Nullable ClientboundAdminViewPacket last;

        Session(String target) {
            this.target = target;
        }
    }

    private record Resolved(String label, @Nullable ServerPlayer online, PlayerQuestData data, TeamInfo team) {
    }

    /**
     * The team whose progress a player view shows: {@code team} is a provider-prefixed team id or {@code null}, with
     * the status and detail sent to the client (see {@link TeamStatus}).
     */
    public record TeamInfo(@Nullable String team, TeamStatus status, String detail) {
        static final TeamInfo NONE = new TeamInfo(null, TeamStatus.NONE, "");
    }

    private static final Map<UUID, Session> VIEWING = new HashMap<>();

    private AdminViews() {
    }

    public static String playerTarget(UUID player) {
        return PLAYER_PREFIX + player;
    }

    public static String teamTarget(String holderKey) {
        return TEAM_PREFIX + holderKey;
    }

    /**
     * Opens the admin view of {@code target} for {@code admin}, focused on {@code focus} when given.
     *
     * @return whether the target exists and the view was sent
     */
    public static boolean open(ServerPlayer admin, String target, @Nullable Identifier focus) {
        if (!QuestlinesPermissions.ADMIN_VIEW.check(admin)) {
            return false;
        }
        Session session = new Session(target);
        if (!send(admin, session, Optional.ofNullable(focus), true)) {
            return false;
        }
        VIEWING.put(admin.getUUID(), session);
        return true;
    }

    /** Whom {@code admin} is viewing, or {@code null}. */
    public static @Nullable String viewing(ServerPlayer admin) {
        Session session = VIEWING.get(admin.getUUID());
        return session == null ? null : session.target;
    }

    public static void handle(ServerPlayer admin, ServerboundAdminPacket packet) {
        Session session = VIEWING.get(admin.getUUID());
        if (packet.action() == ServerboundAdminPacket.Action.CLOSE) {
            if (VIEWING.remove(admin.getUUID()) != null) {
                QuestEngine.resync(admin);
            }
            return;
        }
        if (session == null || !session.target.equals(packet.target()) || !QuestlinesPermissions.ADMIN_VIEW.check(admin)) {
            return;
        }
        if (packet.action() != ServerboundAdminPacket.Action.REFRESH) {
            act(admin, session, packet);
        }
        send(admin, session, packet.quest(), true);
    }

    /**
     * Carries out one action of the screen. A change is reported like the matching {@code /questlines progress} or
     * {@code /questlines lock} command reports it: to the admin, to other operators and to the server log.
     */
    private static void act(ServerPlayer admin, Session session, ServerboundAdminPacket packet) {
        MinecraftServer server = admin.level().getServer();
        Resolved resolved = resolve(server, session.target);
        if (resolved == null || resolved.online() == null) {
            fail(admin, "questlines.admin.offline", "Actions need the player to be online");
            return;
        }
        ServerPlayer target = resolved.online();
        PlayerQuestData data = resolved.data();
        Identifier quest = packet.quest().orElse(null);
        String name = target.getName().getString();
        switch (packet.action()) {
            case COMPLETE, RESET -> {
                if (!QuestlinesPermissions.PROGRESS.check(admin)) {
                    fail(admin, "questlines.admin.no_permission", "You may not do that");
                } else if (quest != null) {
                    boolean complete = packet.action() == ServerboundAdminPacket.Action.COMPLETE;
                    if (complete ? AdminChanges.forceComplete(target, quest) : AdminChanges.reset(target, quest)) {
                        report(admin, complete
                                ? Component.translatableWithFallback("questlines.admin.done_complete", "Completed %s for %s", quest.toString(), name)
                                : Component.translatableWithFallback("questlines.admin.done_reset", "Reset %s for %s", quest.toString(), name));
                    } else {
                        fail(admin, "questlines.admin.unchanged", "Nothing changed");
                    }
                }
            }
            case LOCK, LOCK_ALL, FREEZE_REWARDS -> {
                if (!QuestlinesPermissions.LOCK.check(admin)) {
                    fail(admin, "questlines.admin.no_permission", "You may not do that");
                } else if (packet.action() == ServerboundAdminPacket.Action.FREEZE_REWARDS) {
                    boolean frozen = !data.rewardsFrozen();
                    if (QuestRewards.setFrozen(target, frozen)) {
                        report(admin, frozen
                                ? Component.translatableWithFallback("questlines.admin.done_freeze", "Froze quest rewards of %s", name)
                                : Component.translatableWithFallback("questlines.admin.done_unfreeze", "Unfroze quest rewards of %s", name));
                    }
                } else if (packet.action() == ServerboundAdminPacket.Action.LOCK_ALL) {
                    lock(admin, target, null, !data.progressLocked());
                } else if (quest != null) {
                    lock(admin, target, quest, !data.locked().contains(quest));
                }
            }
            default -> {
            }
        }
    }

    private static void lock(ServerPlayer admin, ServerPlayer target, @Nullable Identifier quest, boolean locked) {
        if (!AdminChanges.setLocked(target, quest, locked)) {
            return;
        }
        String what = quest == null ? "*" : quest.toString();
        String name = target.getName().getString();
        report(admin, locked
                ? Component.translatableWithFallback("questlines.admin.done_lock", "Locked progress of %s for %s", what, name)
                : Component.translatableWithFallback("questlines.admin.done_unlock", "Unlocked progress of %s for %s", what, name));
    }

    /** Reports a change as commands do: {@code sendSuccess} with admin logging, as the admin's own command source. */
    private static void report(ServerPlayer admin, Component message) {
        admin.createCommandSourceStack().sendSuccess(() -> message, true);
    }

    private static void fail(ServerPlayer admin, String key, String fallback) {
        admin.sendSystemMessage(Component.translatableWithFallback(key, fallback).withStyle(ChatFormatting.RED));
    }

    /** Re-sends open views whose target changed; called every server tick. */
    public static void tick(MinecraftServer server) {
        if (VIEWING.isEmpty() || server.getTickCount() % REFRESH_TICKS != 0) {
            return;
        }
        for (Map.Entry<UUID, Session> entry : List.copyOf(VIEWING.entrySet())) {
            ServerPlayer admin = server.getPlayerList().getPlayer(entry.getKey());
            if (admin == null) {
                VIEWING.remove(entry.getKey());
            } else {
                send(admin, entry.getValue(), Optional.empty(), false);
            }
        }
    }

    public static void forget(ServerPlayer player) {
        VIEWING.remove(player.getUUID());
    }

    public static void clear() {
        VIEWING.clear();
    }

    private static boolean send(ServerPlayer admin, Session session, Optional<Identifier> focus, boolean always) {
        Resolved resolved = resolve(admin.level().getServer(), session.target);
        if (resolved == null) {
            return false;
        }
        QuestBook book = QuestBook.get();
        PlayerQuestData data = resolved.data();
        BookView view = BookViews.build(book, data, BookViews.shape(book, data));
        MinecraftServer server = admin.level().getServer();
        TeamInfo team = resolved.team();
        String detail = team.status() == TeamStatus.MOVED ? Teams.label(server, team.detail()) : team.detail();
        ClientboundAdminViewPacket.State state = new ClientboundAdminViewPacket.State(session.target, resolved.label(),
                resolved.online() != null, List.copyOf(data.locked()), data.progressLocked(), data.rewardsFrozen(),
                team.team() == null ? "" : Teams.label(server, team.team()), team.status(), detail);
        ClientboundAdminViewPacket packet = new ClientboundAdminViewPacket(state, focus, view);
        ClientboundAdminViewPacket compare = new ClientboundAdminViewPacket(state, Optional.empty(), view);
        if (!always && compare.equals(session.last)) {
            return true;
        }
        session.last = compare;
        Knot.NETWORKING.sendToPlayer(admin, packet);
        return true;
    }

    private static @Nullable Resolved resolve(@Nullable MinecraftServer server, String target) {
        if (server == null) {
            return null;
        }
        if (target.startsWith(TEAM_PREFIX)) {
            String key = target.substring(TEAM_PREFIX.length());
            return SharedProgress.find(server, key)
                    .map(data -> new Resolved(key, null, data, TeamInfo.NONE))
                    .orElse(null);
        }
        if (!target.startsWith(PLAYER_PREFIX)) {
            return null;
        }
        UUID uuid;
        try {
            uuid = UUID.fromString(target.substring(PLAYER_PREFIX.length()));
        } catch (IllegalArgumentException e) {
            return null;
        }
        ServerPlayer online = server.getPlayerList().getPlayer(uuid);
        if (online != null) {
            String team = Teams.linkedTeam(online);
            return new Resolved(online.getName().getString(), online, QuestEngine.data(online),
                    team == null ? TeamInfo.NONE : new TeamInfo(team, TeamStatus.LINKED, ""));
        }
        Optional<PlayerQuestData> found = ProgressStorage.find(server, uuid);
        if (found.isEmpty()) {
            return null;
        }
        PlayerQuestData stored = found.get();
        NameAndId profile = server.services().nameToIdCache().get(uuid).orElse(new NameAndId(uuid, uuid.toString()));
        TeamInfo team = offlineTeam(stored.team(), Teams.offlineTeam(server, profile));
        // Read-only: holders are looked up, never created; a team without stored progress shows empty progress.
        QuestBook book = QuestBook.get();
        String teamKey = team.team() == null ? null : SharedProgress.teamKey(team.team());
        PlayerQuestData data = stored.routed(quest -> {
            Quest shared = book.quest(quest);
            if (shared == null || !shared.scope().isShared()) {
                return null;
            }
            String key = shared.scope() == ProgressScope.SERVER ? SharedProgress.SERVER : teamKey;
            return key == null ? null : SharedProgress.find(server, key).orElseGet(PlayerQuestData::new);
        });
        return new Resolved(profile.name(), null, data, team);
    }

    /**
     * The team an offline player's view shows, from the team recorded at their last team check ({@code recorded}:
     * {@code null} if never checked, {@link PlayerQuestData#NO_TEAM} for none) and what the providers report now.
     * Their team quests stay linked to the recorded team until they log in, so that is the progress shown; a
     * different current team is reported as {@link TeamStatus#MOVED}.
     */
    public static TeamInfo offlineTeam(@Nullable String recorded, Teams.OfflineTeam live) {
        if (recorded == null) {
            if (!live.known()) {
                return new TeamInfo(null, TeamStatus.UNKNOWN, String.valueOf(live.unknownProvider()));
            }
            return live.team() == null ? TeamInfo.NONE : new TeamInfo(live.team(), TeamStatus.LINKED, "");
        }
        String linked = recorded.isEmpty() ? null : recorded;
        if (!live.known()) {
            return linked == null ? TeamInfo.NONE : new TeamInfo(linked, TeamStatus.LAST_KNOWN, String.valueOf(live.unknownProvider()));
        }
        if (Objects.equals(linked, live.team())) {
            return linked == null ? TeamInfo.NONE : new TeamInfo(linked, TeamStatus.LINKED, "");
        }
        return new TeamInfo(linked, TeamStatus.MOVED, live.team() == null ? "" : live.team());
    }
}
