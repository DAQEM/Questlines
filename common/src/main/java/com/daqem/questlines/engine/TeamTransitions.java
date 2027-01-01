package com.daqem.questlines.engine;

import com.daqem.questlines.book.ProgressScope;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.objective.Objective;
import com.daqem.questlines.config.QuestlinesServerConfig;
import com.daqem.questlines.progress.PlayerQuestData;
import com.daqem.questlines.progress.ProgressStorage;
import com.daqem.questlines.progress.QuestProgress;
import com.daqem.questlines.progress.SharedProgress;
import com.daqem.questlines.team.TeamMerge;
import com.daqem.questlines.team.Teams;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Applies the join and leave policies ({@link TeamMerge}) when a player's team changes, from any team provider and
 * also while the player was offline, and previews what joining or leaving would change.
 */
public final class TeamTransitions {

    /** One team quest whose state changes for the player: its title and the player's view before and after. */
    public record Change(Component quest, Component before, Component after) {
    }

    private TeamTransitions() {
    }

    public static TeamMerge.JoinPolicy joinPolicy() {
        return TeamMerge.JoinPolicy.parse(QuestlinesServerConfig.JOIN_POLICY.get());
    }

    public static TeamMerge.LeavePolicy leavePolicy() {
        return TeamMerge.LeavePolicy.parse(QuestlinesServerConfig.LEAVE_POLICY.get());
    }

    private static List<Quest> teamQuests(QuestBook book) {
        return book.quests().stream().filter(quest -> quest.scope() == ProgressScope.TEAM).toList();
    }

    /**
     * Moves the player's team quest progress when their team differs from the one at the last check. The first check
     * of a player only records their team, so existing saves are never merged by surprise. Returns the previous team
     * when something changed, or {@code null}.
     */
    static @Nullable String applyTeamChange(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        if (server == null) {
            return null;
        }
        PlayerQuestData data = ProgressStorage.get(player);
        String current = Objects.requireNonNullElse(Teams.team(player), PlayerQuestData.NO_TEAM);
        String previous = data.team();
        if (current.equals(previous)) {
            return null;
        }
        data.setTeam(current);
        if (previous == null) {
            return null;
        }
        List<Quest> quests = teamQuests(QuestBook.get());
        if (!previous.isEmpty()) {
            leave(server, data, previous, quests);
        }
        if (!current.isEmpty()) {
            join(server, data, current, quests);
        }
        SharedProgress.markDirty(server);
        return previous;
    }

    private static void leave(MinecraftServer server, PlayerQuestData data, String team, List<Quest> quests) {
        PlayerQuestData holder = SharedProgress.find(server, SharedProgress.teamKey(team)).orElse(null);
        TeamMerge.LeavePolicy policy = leavePolicy();
        for (Quest quest : quests) {
            QuestProgress personal = data.personal().remove(quest.id());
            if (policy == TeamMerge.LeavePolicy.PERSONAL) {
                data.setOwn(quest.id(), personal);
            } else {
                QuestProgress teamRecord = holder == null ? null : holder.own(quest.id());
                data.setOwn(quest.id(), TeamMerge.leaveCopy(teamRecord, claimedInTeam(data.own(quest.id()), teamRecord)));
            }
        }
        data.personal().clear();
    }

    private static boolean claimedInTeam(@Nullable QuestProgress own, @Nullable QuestProgress team) {
        return own != null && team != null && own.isClaimed() && own.completions() == team.completions();
    }

    private static void join(MinecraftServer server, PlayerQuestData data, String team, List<Quest> quests) {
        PlayerQuestData holder = SharedProgress.holder(server, SharedProgress.teamKey(team));
        TeamMerge.JoinPolicy policy = joinPolicy();
        for (Quest quest : quests) {
            QuestProgress personal = data.own(quest.id());
            holder.setOwn(quest.id(), TeamMerge.join(policy, holder.own(quest.id()), personal));
            if (personal != null && !personal.isEmpty()) {
                data.personal().put(quest.id(), personal.copy());
            }
            data.setOwn(quest.id(), TeamMerge.claimRecord(personal));
        }
    }

    // ---------------------------------------------------------------- preview

    /** What changes for the player if they join {@code team} (a provider-prefixed id such as {@code party:<id>}). */
    public static List<Change> previewJoin(ServerPlayer player, String team) {
        MinecraftServer server = player.level().getServer();
        QuestBook book = QuestBook.get();
        PlayerQuestData data = QuestEngine.data(player);
        Set<Identifier> visible = BookViews.shape(book, data).visible();
        PlayerQuestData holder = SharedProgress.find(server, SharedProgress.teamKey(team)).orElse(null);
        String current = Teams.team(player);
        PlayerQuestData oldHolder = current == null ? null : SharedProgress.find(server, SharedProgress.teamKey(current)).orElse(null);
        TeamMerge.JoinPolicy policy = joinPolicy();
        List<Change> changes = new ArrayList<>();
        for (Quest quest : teamQuests(book)) {
            if (!visible.contains(quest.id())) {
                continue;
            }
            QuestProgress before = data.get(quest.id());
            // The record the player brings: their own progress, or what they keep from their current team.
            QuestProgress personal = current == null ? data.own(quest.id()) : afterLeave(data, oldHolder, quest);
            QuestProgress merged = TeamMerge.join(policy, holder == null ? null : holder.own(quest.id()), personal);
            QuestProgress claim = TeamMerge.claimRecord(personal);
            boolean claimed = claim != null && merged != null && claim.completions() == merged.completions();
            add(changes, quest, before, before.isClaimed(), merged, claimed);
        }
        return changes;
    }

    /** What changes for the player if they leave their current team. */
    public static List<Change> previewLeave(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        String current = Teams.team(player);
        if (current == null) {
            return List.of();
        }
        QuestBook book = QuestBook.get();
        PlayerQuestData data = QuestEngine.data(player);
        Set<Identifier> visible = BookViews.shape(book, data).visible();
        PlayerQuestData holder = SharedProgress.find(server, SharedProgress.teamKey(current)).orElse(null);
        List<Change> changes = new ArrayList<>();
        for (Quest quest : teamQuests(book)) {
            if (visible.contains(quest.id())) {
                QuestProgress before = data.get(quest.id());
                QuestProgress after = afterLeave(data, holder, quest);
                add(changes, quest, before, before.isClaimed(), after, after != null && after.isClaimed());
            }
        }
        return changes;
    }

    private static @Nullable QuestProgress afterLeave(PlayerQuestData data, @Nullable PlayerQuestData holder, Quest quest) {
        if (leavePolicy() == TeamMerge.LeavePolicy.PERSONAL) {
            return data.personal().get(quest.id());
        }
        QuestProgress team = holder == null ? null : holder.own(quest.id());
        return TeamMerge.leaveCopy(team, claimedInTeam(data.own(quest.id()), team));
    }

    private static void add(List<Change> changes, Quest quest, @Nullable QuestProgress before, boolean claimedBefore,
                            @Nullable QuestProgress after, boolean claimedAfter) {
        Component from = describe(quest, before, claimedBefore);
        Component to = describe(quest, after, claimedAfter);
        if (!from.getString().equals(to.getString())) {
            changes.add(new Change(quest.title(), from, to));
        }
    }

    /** A short summary of a record: not started, a percentage, completed, claimed or failed, with completions. */
    static Component describe(Quest quest, @Nullable QuestProgress progress, boolean claimed) {
        if (progress == null || progress.isEmpty()) {
            return Component.translatableWithFallback("questlines.party.preview.not_started", "Not started");
        }
        Component state;
        if (progress.isFailed()) {
            state = Component.translatableWithFallback("questlines.party.preview.failed", "Failed");
        } else if (progress.isCompleted()) {
            state = claimed ? Component.translatableWithFallback("questlines.party.preview.claimed", "Claimed")
                    : Component.translatableWithFallback("questlines.party.preview.completed", "Completed");
        } else {
            int done = 0;
            int needed = 0;
            for (Objective objective : quest.objectives()) {
                if (!objective.optional()) {
                    needed += objective.count();
                    done += Math.min(objective.count(), progress.count(objective.id()));
                }
            }
            int percent = needed == 0 ? 0 : done * 100 / needed;
            state = Component.translatableWithFallback("questlines.party.preview.percent", "%s%%", percent);
        }
        if (progress.completions() > 0 && !(progress.completions() == 1 && progress.isCompleted())) {
            return Component.translatableWithFallback("questlines.party.preview.with_completions", "%s, done %sx",
                    state, progress.completions());
        }
        return state;
    }
}
