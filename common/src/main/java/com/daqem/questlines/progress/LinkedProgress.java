package com.daqem.questlines.progress;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Progress of a team or server quest as one player sees it: objectives, completion and timers come from the shared
 * record, while the reward claim stays the player's own. A claim counts for the round (completion count) it was made
 * in, so every member can claim each round of a repeating shared quest once.
 */
final class LinkedProgress extends QuestProgress {

    private final QuestProgress shared;
    private final QuestProgress own;

    LinkedProgress(QuestProgress shared, QuestProgress own) {
        this.shared = shared;
        this.own = own;
    }

    @Override public int completions() { return shared.completions(); }
    @Override public void setCompletions(int completions) { shared.setCompletions(completions); }
    @Override public long startedAt() { return shared.startedAt(); }
    @Override public void setStartedAt(long startedAt) { shared.setStartedAt(startedAt); }
    @Override public boolean isFailed() { return shared.isFailed(); }
    @Override public long failedAt() { return shared.failedAt(); }
    @Override public void setFailedAt(long failedAt) { shared.setFailedAt(failedAt); }
    @Override public int count(String objective) { return shared.count(objective); }
    @Override public void setCount(String objective, int count) { shared.setCount(objective, count); }
    @Override public Map<String, Integer> counts() { return shared.counts(); }
    @Override public boolean isCompleted() { return shared.isCompleted(); }
    @Override public boolean isStarted() { return shared.isStarted(); }
    @Override public boolean isAccepted() { return shared.isAccepted(); }
    @Override public void setAccepted(boolean accepted) { shared.setAccepted(accepted); }
    @Override public long completedAt() { return shared.completedAt(); }
    @Override public void setCompletedAt(long completedAt) { shared.setCompletedAt(completedAt); }
    @Override public Map<UUID, Integer> contributions() { return shared.contributions(); }
    @Override public Set<Integer> grantedOnce() { return shared.grantedOnce(); }

    @Override
    public boolean isClaimed() {
        return own.isClaimed() && own.completions() == shared.completions();
    }

    @Override
    public void setClaimed(boolean claimed) {
        own.setClaimed(claimed);
        own.setCompletions(claimed ? shared.completions() : 0);
    }

    @Override
    public void restart() {
        shared.restart();
        own.setClaimed(false);
        own.setCompletions(0);
    }

    @Override
    public boolean isEmpty() {
        return shared.isEmpty() && own.isEmpty();
    }

    @Override
    public void mergeFrom(QuestProgress other) {
        shared.mergeFrom(other);
    }
}
