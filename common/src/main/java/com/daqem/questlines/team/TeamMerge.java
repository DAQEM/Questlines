package com.daqem.questlines.team;

import com.daqem.questlines.progress.QuestProgress;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

/**
 * What happens to team quest progress when a player joins or leaves a team (FEATURES §5). Pure logic, so the rules
 * are unit tested; {@link com.daqem.questlines.engine.QuestEngine} applies them when the team provider reports a
 * different team for a player.
 *
 * <p>While a player is in a team, their own record of a team quest only holds their reward claim; the progress lives
 * in the team's record. The player's own progress from before joining is kept aside, so it can be given back when they
 * leave with {@link LeavePolicy#PERSONAL}.
 */
public final class TeamMerge {

    /** How a joining player's progress combines with the team's, per quest. */
    public enum JoinPolicy {
        /** The record that is further along wins; on the same round, objective counts are merged by maximum. */
        HIGHEST,
        /** The team keeps its progress; the player's own progress is set aside. */
        TEAM,
        /** The player's progress replaces the team's for every quest the player has progress on. */
        PLAYER;

        public static JoinPolicy parse(String value) {
            return switch (value.trim().toLowerCase(Locale.ROOT)) {
                case "team", "keep_team" -> TEAM;
                case "player", "keep_player" -> PLAYER;
                default -> HIGHEST;
            };
        }
    }

    /** What a leaving player keeps, per quest. */
    public enum LeavePolicy {
        /** The player gets back the progress they had before joining (default). */
        PERSONAL,
        /** The player keeps a copy of the team's progress, including completions, cooldowns and claims. */
        COPY;

        public static LeavePolicy parse(String value) {
            return value.trim().toLowerCase(Locale.ROOT).equals("copy") ? COPY : PERSONAL;
        }
    }

    private TeamMerge() {
    }

    /**
     * The team's record of a quest after a player joins with their own record. Neither input is changed; the result
     * is a new record (or {@code null} when there is no progress at all) with no reward claim, as claims stay with
     * each member.
     */
    public static @Nullable QuestProgress join(JoinPolicy policy, @Nullable QuestProgress team, @Nullable QuestProgress player) {
        boolean noTeam = team == null || team.isEmpty();
        boolean noPlayer = player == null || player.isEmpty();
        if (noTeam && noPlayer) {
            return null;
        }
        QuestProgress result = switch (policy) {
            case TEAM -> noTeam ? null : team.copy();
            case PLAYER -> noPlayer ? team.copy() : withoutContributions(player.copy());
            case HIGHEST -> noTeam ? withoutContributions(player.copy()) : noPlayer ? team.copy() : highest(team, player);
        };
        if (result != null) {
            result.setClaimed(false);
        }
        return result;
    }

    /**
     * Merges by highest progress. The record with more completions is ahead, then a completed one, then one that has
     * not failed, then the one with more objective progress. When both are on the same round with the same outcome,
     * objective counts are merged by maximum, the earlier completion is kept (so a cooldown ends sooner) and the later
     * start of a timed quest (so more time is left).
     */
    public static QuestProgress highest(QuestProgress team, QuestProgress player) {
        int order = compare(team, player);
        QuestProgress ahead = order >= 0 ? team : player;
        QuestProgress behind = order >= 0 ? player : team;
        QuestProgress result = ahead == player ? withoutContributions(player.copy()) : team.copy();
        if (ahead.completions() == behind.completions() && ahead.isCompleted() == behind.isCompleted()
                && ahead.isFailed() == behind.isFailed()) {
            behind.counts().forEach((objective, count) -> {
                if (count > result.count(objective)) {
                    result.setCount(objective, count);
                }
            });
            result.setAccepted(ahead.isAccepted() || behind.isAccepted());
            if (behind.isCompleted() && behind.completedAt() < result.completedAt()) {
                result.setCompletedAt(behind.completedAt());
            }
            if (behind.startedAt() > result.startedAt() && result.startedAt() > 0) {
                result.setStartedAt(behind.startedAt());
            }
        }
        return result;
    }

    /** Positive when {@code a} is further along than {@code b}, negative when behind, 0 when level. */
    public static int compare(QuestProgress a, QuestProgress b) {
        if (a.completions() != b.completions()) {
            return Integer.compare(a.completions(), b.completions());
        }
        if (a.isCompleted() != b.isCompleted()) {
            return a.isCompleted() ? 1 : -1;
        }
        if (a.isFailed() != b.isFailed()) {
            return a.isFailed() ? -1 : 1;
        }
        return Integer.compare(total(a), total(b));
    }

    private static int total(QuestProgress progress) {
        int total = 0;
        for (int count : progress.counts().values()) {
            total += count;
        }
        return total;
    }

    /**
     * The player's own record of a team quest while in a team: only their reward claim. A player who claimed the
     * rewards of a round personally keeps that claim, so they cannot claim the same round again.
     */
    public static @Nullable QuestProgress claimRecord(@Nullable QuestProgress personal) {
        if (personal == null || !personal.isClaimed() || !personal.isCompleted()) {
            return null;
        }
        QuestProgress claim = new QuestProgress();
        claim.setClaimed(true);
        claim.setCompletions(personal.completions());
        return claim;
    }

    /**
     * The record a leaving player keeps with {@link LeavePolicy#COPY}: the team's progress with their own claim.
     */
    public static @Nullable QuestProgress leaveCopy(@Nullable QuestProgress team, boolean claimed) {
        if (team == null || team.isEmpty()) {
            return null;
        }
        QuestProgress copy = withoutContributions(team.copy());
        copy.grantedOnce().clear();
        copy.setClaimed(claimed && copy.isCompleted());
        return copy;
    }

    private static QuestProgress withoutContributions(QuestProgress progress) {
        progress.contributions().clear();
        return progress;
    }
}
