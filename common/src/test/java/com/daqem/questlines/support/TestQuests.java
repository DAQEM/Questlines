package com.daqem.questlines.support;

import com.daqem.arc.api.condition.ICondition;
import com.daqem.questlines.api.EditableType;
import com.daqem.questlines.book.AcceptMode;
import com.daqem.questlines.book.ClaimMode;
import com.daqem.questlines.book.ObjectiveOrder;
import com.daqem.questlines.book.ProgressScope;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.QuestShape;
import com.daqem.questlines.book.QuestTiming;
import com.daqem.questlines.book.Questline;
import com.daqem.questlines.book.QuestDefaults;
import com.daqem.questlines.book.Requirement;
import com.daqem.questlines.book.RequirementMode;
import com.daqem.questlines.book.Visibility;
import com.daqem.questlines.book.Waypoint;
import com.daqem.questlines.book.objective.Objective;
import com.daqem.questlines.book.objective.ObjectiveKind;
import com.daqem.questlines.book.objective.ObjectiveProperties;
import com.daqem.questlines.book.objective.StateTrigger;
import com.daqem.questlines.book.parse.ObjectiveTypes;
import com.daqem.questlines.book.parse.RewardTypes;
import com.daqem.questlines.book.reward.Reward;
import com.daqem.questlines.progress.PlayerQuestData;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStackTemplate;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Builds quests and books for tests without touching anything that needs a running game (the mod's {@code Knot}
 * instance in particular, which needs a loader platform service).
 */
public final class TestQuests {

    public static final String NS = "test";
    public static final Identifier LINE = Identifier.fromNamespaceAndPath(NS, "line");

    private TestQuests() {
    }

    /**
     * Registers the {@code test:dummy} objective and {@code test:reward} reward types for book tests. A type can only be
     * registered once, so test classes share this registration.
     */
    public static void registerTypes() {
        Types.load();
    }

    private static final class Types {
        static {
            ObjectiveTypes.register("test:dummy", EditableType.EMPTY, (context, json, properties) -> new TestObjective(properties));
            RewardTypes.register("test:reward", EditableType.EMPTY, (context, json, title, icon) -> new TestReward());
        }

        static void load() {
        }
    }

    public static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(NS, path);
    }

    public static Builder quest(String path) {
        return new Builder(id(path));
    }

    public static QuestBook book(Quest... quests) {
        List<Identifier> lineIds = Arrays.stream(quests).map(Quest::questline).distinct().toList();
        List<Questline> lines = lineIds.isEmpty()
                ? List.of(new Questline(LINE, Component.literal("Line"), List.of(), null, 0, QuestDefaults.DEFAULT))
                : lineIds.stream().map(id -> new Questline(id, Component.literal(id.getPath()), List.of(), null, 0, QuestDefaults.DEFAULT)).toList();
        return new QuestBook(lines, Arrays.asList(quests), List.of());
    }

    public static final class Builder {
        private final Identifier id;
        private Identifier questline = LINE;
        private final List<Requirement> requires = new ArrayList<>();
        private RequirementMode mode = RequirementMode.ALL;
        private @Nullable String exclusiveGroup;
        private AcceptMode accept = AcceptMode.AUTO;
        private boolean progressBeforeUnlock;
        private ObjectiveOrder objectivesOrder = ObjectiveOrder.ANY;
        private Visibility visibility = Visibility.ALWAYS;
        private boolean optional;
        private final List<Identifier> aliases = new ArrayList<>();
        private final List<Objective> objectives = new ArrayList<>();
        private final List<Reward> rewards = new ArrayList<>();
        private int revealAfter;
        private boolean placeholder;

        private Builder(Identifier id) {
            this.id = id;
        }

        public Builder questline(String linePath) {
            this.questline = id(linePath);
            return this;
        }

        public Builder requires(String... paths) {
            for (String path : paths) {
                requires.add(Requirement.quest(id(path)));
            }
            return this;
        }

        public Builder requires(Requirement... requirements) {
            requires.addAll(Arrays.asList(requirements));
            return this;
        }

        public Builder any() {
            mode = RequirementMode.ANY;
            return this;
        }

        public Builder atLeast(int count) {
            mode = RequirementMode.atLeast(count);
            return this;
        }

        public Builder exclusiveGroup(String group) {
            this.exclusiveGroup = group;
            return this;
        }

        public Builder manualAccept() {
            this.accept = AcceptMode.MANUAL;
            return this;
        }

        public Builder progressBeforeUnlock() {
            this.progressBeforeUnlock = true;
            return this;
        }

        public Builder alias(String path) {
            this.aliases.add(id(path));
            return this;
        }

        public Builder sequential() {
            this.objectivesOrder = ObjectiveOrder.SEQUENTIAL;
            return this;
        }

        public Builder optional() {
            this.optional = true;
            return this;
        }

        public Builder visibility(Visibility visibility) {
            this.visibility = visibility;
            return this;
        }

        public Builder objective(String objectiveId, int count, boolean optional) {
            return objective(objectiveId, count, optional, false);
        }

        private @Nullable Waypoint waypoint;

        public Builder waypoint(Waypoint waypoint) {
            this.waypoint = waypoint;
            return this;
        }

        public Builder objective(Objective objective) {
            objectives.add(objective);
            return this;
        }

        private ClaimMode claim = ClaimMode.MANUAL;

        public Builder claim(ClaimMode claim) {
            this.claim = claim;
            return this;
        }

        public Builder objective(String objectiveId, int count, boolean optional, boolean hiddenUntilPrevious) {
            objectives.add(new TestObjective(new ObjectiveProperties(objectiveId, count, optional, hiddenUntilPrevious, null, null)));
            return this;
        }

        private final List<ICondition> conditions = new ArrayList<>();

        public Builder conditions(ICondition... added) {
            conditions.addAll(Arrays.asList(added));
            return this;
        }

        public Builder rewards(Reward... added) {
            rewards.addAll(Arrays.asList(added));
            return this;
        }

        public Builder reward() {
            rewards.add(new TestReward());
            return this;
        }

        private QuestTiming timing = QuestTiming.NONE;

        private ProgressScope scope = ProgressScope.PLAYER;

        public Builder scope(ProgressScope scope) {
            this.scope = scope;
            return this;
        }

        public Builder timing(QuestTiming timing) {
            this.timing = timing;
            return this;
        }

        public Builder revealAfter(int objectives) {
            this.revealAfter = objectives;
            return this;
        }

        public Builder placeholder() {
            this.placeholder = true;
            return this;
        }

        public Quest build() {
            return new Quest(id, questline, Component.literal(id.getPath()), Component.empty(), List.of(), List.of(), null,
                    0, 0, 1, QuestShape.CIRCLE, List.copyOf(requires), mode, List.copyOf(conditions), exclusiveGroup, accept, progressBeforeUnlock,
                    objectivesOrder, visibility, false, optional, claim, List.copyOf(aliases), List.of(),
                    List.copyOf(objectives), List.copyOf(rewards), List.of(), timing, scope, revealAfter, placeholder, waypoint);
        }
    }

    public static final class TestObjective extends Objective {
        private static final Identifier TYPE = Identifier.fromNamespaceAndPath(NS, "objective");

        public TestObjective(ObjectiveProperties properties) {
            super(properties);
        }

        @Override
        public Identifier type() {
            return TYPE;
        }

        @Override
        public ObjectiveKind kind() {
            return ObjectiveKind.EVENT;
        }

        @Override
        protected Component describe() {
            return Component.literal(id);
        }

        @Override
        protected @Nullable ItemStackTemplate defaultIcon() {
            return null;
        }
    }

    /**
     * A {@link ObjectiveKind#STATE} objective whose evaluated count is set by the test. It never looks at the player,
     * so engine code can evaluate it without a running server.
     */
    public static final class TestStateObjective extends Objective {
        private static final Identifier TYPE = Identifier.fromNamespaceAndPath(NS, "state_objective");

        private final Set<StateTrigger> triggers;
        private final boolean sticky;
        private int value;

        public TestStateObjective(String id, int count, boolean sticky, StateTrigger... triggers) {
            super(new ObjectiveProperties(id, count, false, false, null, null));
            this.sticky = sticky;
            this.triggers = triggers.length == 0 ? Set.of() : EnumSet.copyOf(Arrays.asList(triggers));
        }

        /** The count {@link #evaluate} reports from now on; -1 means "not evaluated". */
        public TestStateObjective value(int value) {
            this.value = value;
            return this;
        }

        @Override
        public int evaluate(ServerPlayer player, QuestBook book, PlayerQuestData data) {
            return value;
        }

        @Override
        public boolean sticky() {
            return sticky;
        }

        @Override
        public Set<StateTrigger> triggers() {
            return triggers;
        }

        @Override
        public Identifier type() {
            return TYPE;
        }

        @Override
        public ObjectiveKind kind() {
            return ObjectiveKind.STATE;
        }

        @Override
        protected Component describe() {
            return Component.literal(id);
        }

        @Override
        protected @Nullable ItemStackTemplate defaultIcon() {
            return null;
        }
    }

    public static final class TestReward extends Reward {
        private static final Identifier TYPE = Identifier.fromNamespaceAndPath(NS, "reward");

        public TestReward() {
            super(null, null);
        }

        @Override
        public Identifier type() {
            return TYPE;
        }

        @Override
        public void grant(ServerPlayer player) {
        }

        @Override
        protected Component describe() {
            return Component.literal("reward");
        }

        @Override
        protected @Nullable ItemStackTemplate defaultIcon() {
            return null;
        }
    }
}
