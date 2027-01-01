package com.daqem.questlines.api;

import com.daqem.knot.events.Event;
import com.daqem.knot.events.EventFactory;
import com.daqem.knot.events.EventResult;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.objective.Objective;
import com.google.gson.JsonObject;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

/**
 * Server-side lifecycle events fired by Questlines. Events named in the present tense ({@code QUEST_PROGRESSING},
 * {@code QUEST_COMPLETING}, {@code QUEST_CLAIMING}) fire before a change and can cancel it with Knot's
 * {@link EventResult}: return {@link EventResult#INTERRUPT_FALSE} to cancel or {@link EventResult#PASS} to allow it.
 * Events named in the past tense fire after the change happened and cannot cancel it.
 */
public final class QuestlinesEvents {

    /** Fired when a locked quest transitions to unlocked for a player. */
    public static final Event<QuestUnlocked> QUEST_UNLOCKED = EventFactory.createLoop(QuestUnlocked.class);

    /**
     * Fired before an objective's progress count changes by playing or through the API. Return
     * {@link EventResult#INTERRUPT_FALSE} to cancel. Force-completing a quest fills its objectives without this event;
     * {@link #QUEST_COMPLETING} covers it.
     */
    public static final Event<QuestProgressing> QUEST_PROGRESSING = EventFactory.createEventResult(QuestProgressing.class);

    /**
     * Fired before a quest is marked completed. Return {@link EventResult#INTERRUPT_FALSE} to cancel; the quest then
     * stays as it was, and completes when it is checked again with its objectives still done.
     */
    public static final Event<QuestCompleting> QUEST_COMPLETING = EventFactory.createEventResult(QuestCompleting.class);

    /** Fired after a quest completed, before its automatically claimed rewards are granted. */
    public static final Event<QuestCompleted> QUEST_COMPLETED = EventFactory.createLoop(QuestCompleted.class);

    /** Fired before a quest's rewards are claimed. Return {@link EventResult#INTERRUPT_FALSE} to cancel. */
    public static final Event<QuestClaiming> QUEST_CLAIMING = EventFactory.createEventResult(QuestClaiming.class);

    /** Fired after a quest was claimed and its rewards were granted. */
    public static final Event<QuestClaimed> QUEST_CLAIMED = EventFactory.createLoop(QuestClaimed.class);

    /** Fired after quest progress is reset for a player. {@code quest} is {@code null} when all progress was reset. */
    public static final Event<QuestReset> QUEST_RESET = EventFactory.createLoop(QuestReset.class);

    /** Fired after the quest book finishes loading or reloading. */
    public static final Event<BookReloaded> BOOK_RELOADED = EventFactory.createLoop(BookReloaded.class);

    /** Fired when a {@code custom} quest reward is granted to a player. */
    public static final Event<CustomReward> CUSTOM_REWARD = EventFactory.createLoop(CustomReward.class);

    /** Fired after a player, team or server stage is added or removed; {@link StageScope} says which. */
    public static final Event<StageChanged> STAGE_CHANGED = EventFactory.createLoop(StageChanged.class);

    /** Fired after a timed quest runs out of time for a player. */
    public static final Event<QuestFailed> QUEST_FAILED = EventFactory.createLoop(QuestFailed.class);

    /** Fired after a repeating quest starts over for a player. */
    public static final Event<QuestRepeated> QUEST_REPEATED = EventFactory.createLoop(QuestRepeated.class);

    private QuestlinesEvents() {
    }

    @FunctionalInterface
    public interface QuestFailed {
        void onQuestFailed(ServerPlayer player, Quest quest);
    }

    @FunctionalInterface
    public interface QuestRepeated {
        void onQuestRepeated(ServerPlayer player, Quest quest, int completions);
    }

    /** Who holds a stage that changed. */
    public enum StageScope {
        /** One of the player's own stages. */
        PLAYER,
        /** A stage of the player's team, held by every member. */
        TEAM,
        /** A server stage, held by every player. */
        SERVER
    }

    @FunctionalInterface
    public interface StageChanged {
        /**
         * @param player the player whose own stage changed ({@link StageScope#PLAYER}), the member whose team's stage
         *               changed ({@link StageScope#TEAM}), or {@code null} for a server stage
         */
        void onStageChanged(StageScope scope, @Nullable ServerPlayer player, String stage, boolean added);
    }

    @FunctionalInterface
    public interface QuestUnlocked {
        void onQuestUnlocked(ServerPlayer player, Quest quest);
    }

    @FunctionalInterface
    public interface QuestProgressing {
        EventResult onQuestProgressing(ServerPlayer player, Quest quest, Objective objective, int previousCount, int newCount);
    }

    @FunctionalInterface
    public interface QuestCompleting {
        EventResult onQuestCompleting(ServerPlayer player, Quest quest);
    }

    @FunctionalInterface
    public interface QuestCompleted {
        void onQuestCompleted(ServerPlayer player, Quest quest);
    }

    @FunctionalInterface
    public interface QuestClaiming {
        EventResult onQuestClaiming(ServerPlayer player, Quest quest);
    }

    @FunctionalInterface
    public interface QuestClaimed {
        void onQuestClaimed(ServerPlayer player, Quest quest);
    }

    @FunctionalInterface
    public interface QuestReset {
        void onQuestReset(ServerPlayer player, @Nullable Quest quest);
    }

    @FunctionalInterface
    public interface BookReloaded {
        void onBookReloaded(QuestBook book);
    }

    @FunctionalInterface
    public interface CustomReward {
        void onCustomReward(ServerPlayer player, Identifier rewardId, JsonObject data);
    }
}
