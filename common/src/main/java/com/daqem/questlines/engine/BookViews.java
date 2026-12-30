package com.daqem.questlines.engine;

import com.daqem.questlines.book.Category;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestTiming;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.Questline;
import com.daqem.questlines.book.Requirement;
import com.daqem.questlines.book.Visibility;
import com.daqem.questlines.book.objective.Objective;
import com.daqem.questlines.book.objective.ObjectiveKind;
import com.daqem.questlines.book.reward.ChoiceReward;
import com.daqem.questlines.book.reward.RandomReward;
import com.daqem.questlines.book.reward.Reward;
import com.daqem.questlines.book.reward.RewardTable;
import com.daqem.questlines.book.reward.TableReward;
import com.daqem.questlines.network.view.BookView;
import com.daqem.questlines.network.view.CategoryView;
import com.daqem.questlines.network.view.ContributorView;
import com.daqem.questlines.network.view.ObjectiveView;
import com.daqem.questlines.network.view.QuestProgressView;
import com.daqem.questlines.network.view.QuestView;
import com.daqem.questlines.network.view.QuestlineView;
import com.daqem.questlines.network.view.RequirementView;
import com.daqem.questlines.network.view.RewardView;
import com.daqem.questlines.network.view.WaypointView;
import com.daqem.questlines.progress.PlayerQuestData;
import com.daqem.questlines.progress.QuestProgress;
import com.daqem.questlines.progress.QuestState;
import com.daqem.questlines.team.Teams;
import com.google.common.hash.Hashing;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStackTemplate;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Builds the filtered view of the book that is sent to one player. Quests the player may not see are left out
 * entirely, so secret content never reaches the client.
 */
public final class BookViews {

    private BookViews() {
    }

    private static final long SALT = new SecureRandom().nextLong();

    /**
     * Fingerprint of what the player can see; when it changes the full book is resent.
     *
     * @param placeholders        quests sent as "???" nodes because they are hidden and have {@code placeholder: true}
     * @param completedQuestlines questlines the player completed, sent as {@link QuestlineView#completed()}
     * @param metRequirements     the met requirements among those sent with visible quests, sent as
     *                            {@link RequirementView#met()}. Whether a requirement is met does not depend on the quest
     *                            that has it, so one set serves every quest.
     */
    public record Shape(Set<Identifier> visible, Set<Identifier> detailed, Map<Identifier, List<String>> visibleObjectives,
                        int inboxSize, Set<Identifier> placeholders, Set<Identifier> completedQuestlines,
                        Set<Requirement> metRequirements) {
    }

    /**
     * The id a placeholder quest is sent under (see {@link QuestView#isPlaceholderId}). It is stable for a server
     * session so edges and selection work, but does not reveal the quest's real id.
     */
    public static Identifier placeholderId(Identifier quest) {
        String hash = Hashing.sha256()
                .hashString(SALT + "|" + quest, StandardCharsets.UTF_8).toString().substring(0, 16);
        return Identifier.fromNamespaceAndPath(QuestView.PLACEHOLDER_NAMESPACE, QuestView.PLACEHOLDER_PREFIX + hash);
    }

    public static Shape shape(QuestBook book, PlayerQuestData data) {
        Map<Identifier, Boolean> visibility = QuestStates.visibility(book, data);
        // Presized: a book of a few thousand quests otherwise spends much of this method growing hash tables.
        int quests = book.quests().size();
        Set<Identifier> visible = HashSet.newHashSet(quests);
        Set<Identifier> detailed = HashSet.newHashSet(quests);
        Map<Identifier, List<String>> visibleObjectives = HashMap.newHashMap(quests);
        Set<Identifier> placeholders = new HashSet<>();
        for (Quest quest : book.quests()) {
            if (!visibility.getOrDefault(quest.id(), false)) {
                if (quest.placeholder() && quest.visibility() != Visibility.NEVER) {
                    placeholders.add(quest.id());
                }
                continue;
            }
            visible.add(quest.id());
            if (!hideDetails(book, data, quest)) {
                detailed.add(quest.id());
                visibleObjectives.put(quest.id(), shownObjectives(quest, data.get(quest.id())));
            }
        }
        Set<Requirement> checked = new HashSet<>();
        Set<Requirement> met = new HashSet<>();
        for (Identifier id : visible) {
            Quest quest = book.quest(id);
            for (Requirement req : quest == null ? List.<Requirement>of() : quest.requires()) {
                if (checked.add(req) && isRequirementVisible(book, req, visible) && QuestStates.isRequirementMet(book, data, req)) {
                    met.add(req);
                }
            }
        }
        Set<Identifier> completedQuestlines = new HashSet<>();
        for (Questline questline : book.questlines()) {
            if (QuestStates.isQuestlineCompleted(book, data, questline.id())) {
                completedQuestlines.add(questline.id());
            }
        }
        return new Shape(visible, detailed, visibleObjectives, data.inbox().size(), placeholders, completedQuestlines, met);
    }

    /**
     * The shape after an update that changed the objective counts of {@code changed} but no quest's state (no unlock,
     * completion, failure or exclusion): visibility, details and questline completion depend only on states, so just
     * the changed quests' shown objectives, the requirements that point at them (a started or objective requirement
     * can turn met by counts alone) and the inbox size are re-checked. Returns {@code previous} itself when nothing
     * changed.
     */
    public static Shape reshape(Shape previous, QuestBook book, PlayerQuestData data, Collection<Identifier> changed) {
        Map<Identifier, List<String>> objectives = null;
        Set<Requirement> met = null;
        for (Identifier id : changed) {
            Quest quest = book.quest(id);
            if (quest == null) {
                continue;
            }
            if (previous.detailed().contains(id)) {
                List<String> shown = shownObjectives(quest, data.get(id));
                if (!shown.equals(previous.visibleObjectives().get(id))) {
                    if (objectives == null) {
                        objectives = new HashMap<>(previous.visibleObjectives());
                    }
                    objectives.put(id, shown);
                }
            }
            for (Identifier dependentId : book.dependentsAffectedBy(quest)) {
                Quest dependent = previous.visible().contains(dependentId) ? book.quest(dependentId) : null;
                if (dependent == null) {
                    continue;
                }
                for (Requirement req : dependent.requires()) {
                    if (!isRequirementVisible(book, req, previous.visible())) {
                        continue;
                    }
                    boolean now = QuestStates.isRequirementMet(book, data, req);
                    Set<Requirement> current = met != null ? met : previous.metRequirements();
                    if (now != current.contains(req)) {
                        if (met == null) {
                            met = new HashSet<>(previous.metRequirements());
                        }
                        if (now) {
                            met.add(req);
                        } else {
                            met.remove(req);
                        }
                    }
                }
            }
        }
        int inbox = data.inbox().size();
        if (objectives == null && met == null && inbox == previous.inboxSize()) {
            return previous;
        }
        return new Shape(previous.visible(), previous.detailed(),
                objectives != null ? objectives : previous.visibleObjectives(), inbox, previous.placeholders(),
                previous.completedQuestlines(), met != null ? met : previous.metRequirements());
    }

    private static List<String> shownObjectives(Quest quest, QuestProgress progress) {
        List<String> shownIds = new ArrayList<>();
        List<Objective> objectives = quest.objectives();
        for (int i = 0; i < objectives.size(); i++) {
            if (QuestStates.isObjectiveVisible(quest, progress, i)) {
                // Objectives behind reveal_after_objectives are listed by position only, so revealing
                // them changes the shape and resends the book.
                shownIds.add(QuestStates.isObjectivePlaceholder(quest, progress, i) ? "?" : objectives.get(i).id());
            }
        }
        return shownIds;
    }

    private static boolean hideDetails(QuestBook book, PlayerQuestData data, Quest quest) {
        return quest.hideDetailsUntilUnlocked() && QuestStates.state(book, data, quest) == QuestState.LOCKED;
    }

    public static BookView build(QuestBook book, PlayerQuestData data, Shape shape) {
        return build(book, data, shape, null);
    }

    public static BookView build(QuestBook book, PlayerQuestData data, Shape shape, @Nullable ServerPlayer viewer) {
        List<QuestView> quests = new ArrayList<>();
        List<QuestProgressView> progress = new ArrayList<>();
        Map<Identifier, Boolean> questlinesWithQuests = new HashMap<>();
        for (Quest quest : book.quests()) {
            if (!shape.visible().contains(quest.id())) {
                continue;
            }
            boolean detailed = shape.detailed().contains(quest.id());
            quests.add(questView(book, data, quest, detailed, shape));
            progress.add(progressView(book, data, quest, viewer));
            questlinesWithQuests.put(quest.questline(), true);
        }
        for (Quest quest : book.quests()) {
            if (shape.placeholders().contains(quest.id())) {
                quests.add(placeholderView(quest));
                progress.add(new QuestProgressView(placeholderId(quest.id()), QuestState.LOCKED, Map.of(), false, 0L, 0L, 0));
                questlinesWithQuests.put(quest.questline(), true);
            }
        }
        List<QuestlineView> questlines = new ArrayList<>();
        Set<Identifier> usedCategories = new HashSet<>();
        for (Questline questline : book.questlines()) {
            if (questlinesWithQuests.containsKey(questline.id())) {
                if (questline.category() != null) {
                    usedCategories.add(questline.category());
                }
                Optional<Identifier> visibleFocus = questline.focus() != null && shape.visible().contains(questline.focus())
                        ? Optional.of(questline.focus()) : Optional.empty();
                questlines.add(new QuestlineView(questline.id(), questline.title(), questline.description(),
                        Optional.ofNullable(questlineIcon(book, questline)), questline.order(),
                        Optional.ofNullable(questline.category()), visibleFocus, questline.appearance(),
                        shape.completedQuestlines().contains(questline.id())));
            }
        }
        List<CategoryView> categories = new ArrayList<>();
        for (Category category : book.categories()) {
            if (usedCategories.contains(category.id())) {
                categories.add(new CategoryView(category.id(), category.title(), category.order(), category.collapsedByDefault()));
            }
        }
        return new BookView(Optional.ofNullable(book.title()), categories, questlines, quests, progress, List.copyOf(data.inbox()),
                book.appearance());
    }

    private static ItemStackTemplate questlineIcon(QuestBook book, Questline questline) {
        if (questline.icon() != null) {
            return questline.icon();
        }
        for (Quest quest : book.questsIn(questline.id())) {
            ItemStackTemplate icon = quest.displayIcon();
            if (icon != null) {
                return icon;
            }
        }
        return null;
    }

    /** A "???" node in place of a hidden quest: position and shape only, nothing that names or describes it. */
    private static QuestView placeholderView(Quest quest) {
        return QuestView.builder(placeholderId(quest.id()), quest.questline(), QuestView.HIDDEN).position(quest.x(), quest.y())
                .size(quest.size()).shape(quest.shape()).requirementMode(quest.requirementMode())
                .objectivesOrder(quest.objectivesOrder()).optional(quest.optional()).detailsHidden(true).scope(quest.scope())
                .build();
    }

    private static QuestView questView(QuestBook book, PlayerQuestData data, Quest quest, boolean detailed, Shape shape) {
        List<RequirementView> requires = new ArrayList<>();
        for (Requirement req : quest.requires()) {
            if (req.kind() == Requirement.Kind.QUEST && shape.placeholders().contains(req.target())) {
                // Edges into a placeholder are kept so the "???" node sits in the graph, under its hidden id. They
                // always read as unmet, so the edge does not tell whether the hidden quest is done.
                requires.add(new RequirementView(req.kind(), placeholderId(req.target()), "", req.state(), QuestView.HIDDEN, false));
                continue;
            }
            if (!isRequirementVisible(book, req, shape.visible())) {
                continue;
            }
            requires.add(new RequirementView(req.kind(), req.target(), req.objective() == null ? "" : req.objective(),
                    req.state(), requirementLabel(book, req, shape.detailed()), shape.metRequirements().contains(req)));
        }
        List<ObjectiveView> objectives = new ArrayList<>();
        List<RewardView> rewards = new ArrayList<>();
        if (detailed) {
            QuestProgress progress = data.get(quest.id());
            List<Objective> allObjectives = quest.objectives();
            for (int i = 0; i < allObjectives.size(); i++) {
                if (!QuestStates.isObjectiveVisible(quest, progress, i)) {
                    continue;
                }
                Objective objective = allObjectives.get(i);
                if (QuestStates.isObjectivePlaceholder(quest, progress, i)) {
                    objectives.add(new ObjectiveView("?" + i, QuestView.HIDDEN, Optional.empty(), 1, ObjectiveKind.STATE, false));
                    continue;
                }
                List<ItemStackTemplate> icons = objective.displayIcons();
                objectives.add(new ObjectiveView(objective.id(), objective.displayText(), Optional.ofNullable(objective.displayIcon()),
                        objective.count(), objective.kind(), objective.optional(), icons.size() > 1 ? icons : List.of(), objective.unit()));
            }
            boolean revealed = QuestStates.isRevealed(quest, progress);
            for (Reward reward : quest.rewards()) {
                rewards.add(revealed ? scoped(quest, reward, rewardView(reward)) : new RewardView(QuestView.HIDDEN, Optional.empty(), 1));
            }
        }
        boolean completed = data.get(quest.id()).isCompleted();
        return new QuestView(
                quest.id(),
                quest.questline(),
                quest.title(),
                detailed ? quest.subtitle() : Component.empty(),
                detailed ? quest.description() : List.of(),
                completed ? quest.completionText() : List.of(),
                Optional.ofNullable(quest.displayIcon()),
                quest.x(),
                quest.y(),
                quest.size(),
                quest.shape(),
                requires,
                quest.requirementMode(),
                quest.objectivesOrder(),
                quest.optional(),
                !detailed,
                quest.claim().isAutomatic() && !quest.hasChoiceReward(),
                quest.tags(),
                objectives,
                rewards,
                quest.scope(),
                detailed ? quest.waypoints().stream().map(WaypointView::of).toList() : List.of());
    }

    /** Adds who receives a reward ("top 3 contributors") to its text on team and server quests. */
    private static RewardView scoped(Quest quest, Reward reward, RewardView view) {
        if (!quest.scope().isShared() || reward.scope().isMember()) {
            return view;
        }
        Component note = switch (reward.scope().kind()) {
            case CONTRIBUTORS -> Component.translatable("questlines.reward_scope.contributors");
            case ONCE -> Component.translatable("questlines.reward_scope.once");
            case TOP -> Component.translatable("questlines.reward_scope.top", reward.scope().top());
            case MEMBER -> Component.empty();
        };
        Component text = Component.translatable("questlines.reward_scope.format", view.text(), note);
        return new RewardView(text, view.icon(), view.count(), view.kind(), view.options(), view.item());
    }

    private static RewardView rewardView(Reward reward) {
        if (reward instanceof ChoiceReward choice) {
            List<RewardView.Option> options = new ArrayList<>();
            for (Reward option : choice.options()) {
                options.add(new RewardView.Option(option.displayText(), Optional.ofNullable(option.displayIcon()),
                        option.displayCount(), -1F, Optional.ofNullable(option.receivedItem())));
            }
            return new RewardView(reward.displayText(), Optional.ofNullable(reward.displayIcon()), reward.displayCount(),
                    RewardView.Kind.CHOICE, options);
        }
        if (reward instanceof RandomReward random) {
            List<RewardView.Option> options = new ArrayList<>();
            if (!random.hidePreview()) {
                RewardTable table = random.table();
                for (RewardTable.Entry entry : table.entries()) {
                    Reward entryReward = entry.reward();
                    options.add(new RewardView.Option(entryReward.displayText(), Optional.ofNullable(entryReward.displayIcon()),
                            entryReward.displayCount(), table.chanceOf(entry), Optional.ofNullable(entryReward.receivedItem())));
                }
            }
            return new RewardView(reward.displayText(), Optional.ofNullable(reward.displayIcon()), reward.displayCount(),
                    RewardView.Kind.RANDOM, options);
        }
        if (reward instanceof TableReward tableReward) {
            List<RewardView.Option> options = new ArrayList<>();
            if (!tableReward.hidePreview()) {
                for (RewardTable.Entry entry : tableReward.table().entries()) {
                    Reward entryReward = entry.reward();
                    options.add(new RewardView.Option(entryReward.displayText(), Optional.ofNullable(entryReward.displayIcon()),
                            entryReward.displayCount(), -1F, Optional.ofNullable(entryReward.receivedItem())));
                }
            }
            return new RewardView(reward.displayText(), Optional.ofNullable(reward.displayIcon()), reward.displayCount(),
                    RewardView.Kind.TABLE, options);
        }
        return new RewardView(reward.displayText(), Optional.ofNullable(reward.displayIcon()), reward.displayCount(),
                RewardView.Kind.SIMPLE, List.of(), Optional.ofNullable(reward.receivedItem()));
    }

    private static boolean isRequirementVisible(QuestBook book, Requirement req, Set<Identifier> visible) {
        if (req.kind() == Requirement.Kind.QUESTLINE) {
            for (Quest member : book.questsIn(req.target())) {
                if (visible.contains(member.id())) {
                    return true;
                }
            }
            return false;
        }
        return visible.contains(req.target());
    }

    private static Component requirementLabel(QuestBook book, Requirement req, Set<Identifier> detailed) {
        return switch (req.kind()) {
            case QUEST -> {
                Quest target = book.quest(req.target());
                yield target != null ? target.title() : Component.literal(req.target().toString());
            }
            case QUESTLINE -> {
                Questline line = book.questline(req.target());
                yield line != null ? line.title() : Component.literal(req.target().toString());
            }
            case OBJECTIVE -> {
                Quest target = book.quest(req.target());
                if (target == null) {
                    yield Component.literal(req.describe());
                }
                if (!detailed.contains(target.id())) {
                    yield target.title();
                }
                Objective objective = target.objective(req.objective());
                if (objective == null) {
                    yield target.title();
                }
                yield Component.empty().append(target.title()).append(Component.literal(": ")).append(objective.displayText());
            }
        };
    }

    public static QuestProgressView progressView(QuestBook book, PlayerQuestData data, Quest quest) {
        return progressView(book, data, quest, null);
    }

    /** The progress view of a quest; with a {@code viewer}, team and server quests include their leaderboard. */
    public static QuestProgressView progressView(QuestBook book, PlayerQuestData data, Quest quest, @Nullable ServerPlayer viewer) {
        QuestProgress progress = data.get(quest.id());
        Map<String, Integer> counts = new HashMap<>();
        boolean revealed = QuestStates.isRevealed(quest, progress);
        for (int i = 0; i < quest.objectives().size(); i++) {
            Objective objective = quest.objectives().get(i);
            if (!revealed && i >= quest.revealAfterObjectives()) {
                continue;
            }
            int count = progress.isCompleted() ? Math.max(progress.count(objective.id()), objective.optional() ? 0 : objective.count())
                    : progress.count(objective.id());
            if (count > 0) {
                counts.put(objective.id(), Math.min(count, objective.count()));
            }
        }
        QuestState state = QuestStates.state(book, data, quest);
        QuestTiming timing = quest.timing();
        long deadline = timing.timed() && state == QuestState.ACTIVE && progress.startedAt() > 0
                ? progress.startedAt() + timing.timeLimitMillis() : 0L;
        long resetAt = 0L;
        if ((state == QuestState.CLAIMED || state == QuestState.FAILED) && timing.canRepeat(progress.completions())) {
            resetAt = timing.nextReset(state == QuestState.FAILED ? progress.failedAt() : progress.completedAt(), QuestTimers.ZONE);
        }
        if (timing.windowed()) {
            long now = System.currentTimeMillis();
            if (state == QuestState.LOCKED && !timing.isOpen(now, QuestTimers.ZONE)) {
                // Shown as "opens in" for locked quests.
                long opens = timing.nextOpening(now, QuestTimers.ZONE);
                if (opens > 0) {
                    resetAt = opens;
                }
            }
            long end = timing.windowEnd(now, QuestTimers.ZONE);
            if (end > now && (state == QuestState.ACTIVE || state == QuestState.AVAILABLE)) {
                deadline = deadline > 0 ? Math.min(deadline, end) : end;
            }
        }
        List<ContributorView> leaderboard = viewer != null && quest.scope().isShared()
                ? leaderboard(progress, viewer) : List.of();
        return new QuestProgressView(quest.id(), state, counts, data.pinned().contains(quest.id()),
                deadline, resetAt, progress.completions(), leaderboard);
    }

    private static List<ContributorView> leaderboard(QuestProgress progress, ServerPlayer viewer) {
        MinecraftServer server = viewer.level().getServer();
        List<QuestProgress.Contribution> board = progress.leaderboard();
        List<ContributorView> rows = new ArrayList<>();
        for (int i = 0; i < board.size(); i++) {
            QuestProgress.Contribution row = board.get(i);
            boolean self = row.player().equals(viewer.getUUID());
            if (i < QuestProgressView.LEADERBOARD_SIZE || self) {
                rows.add(new ContributorView(i + 1, server == null ? row.player().toString() : Teams.name(server, row.player()),
                        row.amount(), self));
            }
            if (i >= QuestProgressView.LEADERBOARD_SIZE && self) {
                break;
            }
        }
        return rows;
    }
}
