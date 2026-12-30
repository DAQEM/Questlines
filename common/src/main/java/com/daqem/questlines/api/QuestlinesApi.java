package com.daqem.questlines.api;

import com.daqem.questlines.team.Teams;
import com.daqem.questlines.book.parse.Definitions;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.Questline;
import com.daqem.questlines.book.parse.ObjectiveTypes;
import com.daqem.questlines.book.parse.RewardTypes;
import com.daqem.questlines.book.reward.RewardTable;
import com.daqem.questlines.engine.AdminChanges;
import com.daqem.questlines.engine.QuestEngine;
import com.daqem.questlines.engine.QuestRewards;
import com.daqem.questlines.engine.QuestStates;
import com.daqem.questlines.engine.Stages;
import com.daqem.questlines.progress.QuestProgress;
import com.daqem.questlines.progress.QuestState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

import java.util.Map;

/**
 * Public entry point for other mods to inspect the loaded quest book, query and mutate player progress,
 * and register custom objective or reward types. Subscribe to lifecycle callbacks on {@link QuestlinesEvents}.
 */
public final class QuestlinesApi {

    private QuestlinesApi() {
    }

    // ------------------------------------------------------------------ book

    public static QuestBook book() {
        return QuestBook.get();
    }

    public static @Nullable Quest quest(Identifier questId) {
        return QuestBook.get().quest(questId);
    }

    public static @Nullable Questline questline(Identifier questlineId) {
        return QuestBook.get().questline(questlineId);
    }

    public static @Nullable RewardTable rewardTable(Identifier tableId) {
        return QuestBook.get().rewardTable(tableId);
    }

    // ---------------------------------------------------------------- stages

    /** Whether the player holds a stage, personally, through their team or as a server stage. See {@link Stages}. */
    public static boolean hasStage(ServerPlayer player, String stage) {
        return Stages.has(player, stage);
    }

    /**
     * Adds or removes one of the player's own stages; returns whether it changed.
     *
     * @throws IllegalArgumentException if the stage name is not valid (see {@link Stages#isValid})
     */
    public static boolean setStage(ServerPlayer player, String stage, boolean add) {
        return Stages.set(player, stage, add);
    }

    /**
     * Adds or removes a server-wide stage; returns whether it changed.
     *
     * @throws IllegalArgumentException if the stage name is not valid (see {@link Stages#isValid})
     */
    public static boolean setServerStage(MinecraftServer server, String stage, boolean add) {
        return Stages.setServer(server, stage, add);
    }

    /**
     * Adds or removes a stage of the player's team (from the active team provider); without a team the stage is the
     * player's own. Returns whether anything changed.
     *
     * @throws IllegalArgumentException if the stage name is not valid (see {@link Stages#isValid})
     */
    public static boolean setTeamStage(ServerPlayer member, String stage, boolean add) {
        return Stages.setTeam(member, stage, add);
    }

    // --------------------------------------------------------- progress read

    /**
     * Registers a team provider for {@code scope: team} quests under a name that the server config's
     * {@code teams.provider} can select ({@code auto} asks every provider in registration order). Like the other
     * {@code register} methods, call it during mod initialization; it is thread-safe.
     *
     * @throws IllegalStateException when a provider with that name is already registered
     */
    public static void registerTeamProvider(String name, TeamProvider provider) {
        Teams.register(name, provider);
    }

    /** The player's team as {@code <provider>:<id>}, or {@code null} when they have none. */
    public static @Nullable String team(ServerPlayer player) {
        return Teams.team(player);
    }

    public static QuestState state(ServerPlayer player, Identifier questId) {
        QuestBook book = QuestBook.get();
        Quest quest = book.quest(questId);
        return quest == null ? QuestState.LOCKED : QuestStates.state(book, QuestEngine.data(player), quest);
    }

    public static boolean isCompleted(ServerPlayer player, Identifier questId) {
        return QuestStates.isCompleted(QuestEngine.data(player), questId);
    }

    public static boolean isQuestlineCompleted(ServerPlayer player, Identifier questlineId) {
        return QuestStates.isQuestlineCompleted(QuestBook.get(), QuestEngine.data(player), questlineId);
    }

    public static int objectiveProgress(ServerPlayer player, Identifier questId, String objectiveId) {
        return QuestEngine.data(player).get(questId).count(objectiveId);
    }

    /**
     * A snapshot of the player's progress of a quest, as they see it (shared progress for team and server quests).
     * Changing the snapshot changes nothing; use the methods below, which notify listeners and sync the client.
     */
    public static QuestProgress questProgress(ServerPlayer player, Identifier questId) {
        return QuestEngine.data(player).get(questId).copy();
    }

    // -------------------------------------------------------- progress write

    /**
     * Adds progress to an objective, up to its target, when the quest can progress and the objective is unlocked.
     * Returns how much was added: 0 when nothing changed or a {@link QuestlinesEvents#QUEST_PROGRESSING} listener
     * cancelled it.
     */
    public static int addProgress(ServerPlayer player, Identifier questId, String objectiveId, int amount) {
        return QuestEngine.addProgress(player, questId, objectiveId, amount);
    }

    /** Accepts an available quest ({@code accept: manual}). Returns whether it was accepted. */
    public static boolean acceptQuest(ServerPlayer player, Identifier questId) {
        return QuestEngine.accept(player, questId);
    }

    /** See {@link AdminChanges#setProgress}. */
    public static boolean setProgress(ServerPlayer player, Identifier questId, String objectiveId, int value) {
        return AdminChanges.setProgress(player, questId, objectiveId, value);
    }

    /** See {@link AdminChanges#forceComplete}. */
    public static boolean completeQuest(ServerPlayer player, Identifier questId) {
        return AdminChanges.forceComplete(player, questId);
    }

    /** Force-completes every quest of a questline. Returns the number of newly completed quests. */
    public static int completeQuestline(ServerPlayer player, Identifier questlineId) {
        return AdminChanges.completeQuestline(player, questlineId);
    }

    /**
     * Claims a completed quest that has no choice rewards; a quest with choice rewards needs
     * {@link #claimQuest(ServerPlayer, Identifier, Map)}. Returns whether the rewards were granted.
     */
    public static boolean claimQuest(ServerPlayer player, Identifier questId) {
        return QuestRewards.claim(player, questId, Map.of());
    }

    /** See {@link QuestRewards#claim}. */
    public static boolean claimQuest(ServerPlayer player, Identifier questId, Map<Integer, Integer> choices) {
        return QuestRewards.claim(player, questId, choices);
    }

    /** Resets a quest's progress. Returns whether the quest had any progress to reset. */
    public static boolean resetQuest(ServerPlayer player, Identifier questId) {
        return AdminChanges.reset(player, questId);
    }

    /** Resets every quest of a questline. Returns the number of quests that had progress to reset. */
    public static int resetQuestline(ServerPlayer player, Identifier questlineId) {
        return AdminChanges.resetQuestline(player, questlineId);
    }

    /** Resets all of the player's progress, including their share of team and server quests. */
    public static void resetAll(ServerPlayer player) {
        AdminChanges.resetAll(player);
    }

    // --------------------------------------------------------- registration
    //
    // Register during mod initialization; registration is thread-safe. A name can be registered once: registering a
    // name that is taken, a built-in one included, throws an IllegalStateException. Use a namespaced name such as
    // "mymod:sculpt".

    /**
     * Registers an objective type: its own fields (for the editor's inspector, the exported schema and the check every
     * objective gets before it is parsed) and its parser. The fields every objective has ({@code id}, {@code count},
     * {@code title}, ...) are added to {@code fields} and read before {@code parser} runs.
     *
     * @throws IllegalArgumentException when the name is not lowercase
     * @throws IllegalStateException    when an objective type with that name is already registered
     */
    public static void registerObjectiveType(String name, EditableType fields, ObjectiveTypes.Parser parser) {
        ObjectiveTypes.register(name, fields, parser);
    }

    /**
     * Registers a reward type: its own fields and its parser, as for objectives. The fields every reward has
     * ({@code title}, {@code icon}, {@code reward_scope}, {@code top}) are added to {@code fields}.
     *
     * @throws IllegalArgumentException when the name is not lowercase
     * @throws IllegalStateException    when a reward type with that name is already registered
     */
    public static void registerRewardType(String name, EditableType fields, RewardTypes.Parser parser) {
        RewardTypes.register(name, fields, parser);
    }

    /**
     * Registers a questline decoration type and its inspector fields.
     *
     * @throws IllegalStateException when a decoration type with that name is already registered
     */
    public static void registerDecorationType(String name, EditableType fields) {
        Definitions.registerDecoration(name, fields);
    }
}
