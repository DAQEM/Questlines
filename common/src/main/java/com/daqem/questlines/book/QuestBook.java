package com.daqem.questlines.book;

import com.daqem.questlines.book.parse.ParseContext;
import com.daqem.questlines.book.reward.RewardTable;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStackTemplate;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Everything the server offers, merged from all sources. Immutable; replaced as a whole on reload.
 */
public final class QuestBook {

    public static final QuestBook EMPTY = new QuestBook(List.of(), List.of(), List.of());

    private static QuestBook current = EMPTY;

    private final @Nullable Component title;
    private final List<Category> categories;
    private final Map<Identifier, Category> categoriesById;
    private final List<Questline> questlines;
    private final Map<Identifier, Questline> questlinesById;
    private final Map<Identifier, Quest> quests;
    private final Map<Identifier, Identifier> aliases;
    private final Map<Identifier, List<Quest>> questsByQuestline;
    private final Map<Identifier, List<Identifier>> dependents;
    private final Map<Identifier, List<Identifier>> questlineDependents;
    private final Map<String, List<Quest>> exclusiveGroups;
    private final Map<Identifier, RewardTable> rewardTables;
    private final List<BookProblem> problems;
    /** Set once by the parser, right after construction. */
    private Appearance appearance = Appearance.NONE;

    public QuestBook(Collection<Questline> questlines, Collection<Quest> quests, List<BookProblem> problems) {
        this(null, List.of(), questlines, quests, Map.of(), problems);
    }

    public QuestBook(Collection<Questline> questlines, Collection<Quest> quests, Map<Identifier, RewardTable> rewardTables,
                     List<BookProblem> problems) {
        this(null, List.of(), questlines, quests, rewardTables, problems);
    }

    public QuestBook(@Nullable Component title, Collection<Category> categories, Collection<Questline> questlines,
                     Collection<Quest> quests, Map<Identifier, RewardTable> rewardTables, List<BookProblem> problems) {
        this.title = title;
        this.categories = categories.stream()
                .sorted(Comparator.comparingInt(Category::order).thenComparing(category -> category.id().toString()))
                .toList();
        this.categoriesById = new LinkedHashMap<>();
        this.categories.forEach(category -> categoriesById.put(category.id(), category));
        this.questlines = questlines.stream()
                .sorted(Comparator.comparingInt(Questline::order).thenComparing(questline -> questline.id().toString()))
                .toList();
        this.questlinesById = new LinkedHashMap<>();
        this.questlines.forEach(questline -> questlinesById.put(questline.id(), questline));
        this.quests = new LinkedHashMap<>();
        this.aliases = new HashMap<>();
        this.questsByQuestline = new HashMap<>();
        Map<Identifier, Set<Identifier>> directDeps = new HashMap<>();
        Map<Identifier, Set<Identifier>> lineDeps = new HashMap<>();
        Map<String, List<Quest>> groups = new HashMap<>();
        for (Quest quest : quests) {
            this.quests.put(quest.id(), quest);
            for (Identifier alias : quest.aliases()) {
                this.aliases.putIfAbsent(alias, quest.id());
            }
            this.questsByQuestline.computeIfAbsent(quest.questline(), id -> new ArrayList<>()).add(quest);
            if (quest.exclusiveGroup() != null) {
                groups.computeIfAbsent(quest.exclusiveGroup(), g -> new ArrayList<>()).add(quest);
            }
            for (Requirement requirement : quest.requires()) {
                if (requirement.kind() == Requirement.Kind.QUESTLINE) {
                    lineDeps.computeIfAbsent(requirement.target(), id -> new LinkedHashSet<>()).add(quest.id());
                } else {
                    directDeps.computeIfAbsent(requirement.target(), id -> new LinkedHashSet<>()).add(quest.id());
                }
            }
        }
        this.dependents = new HashMap<>();
        directDeps.forEach((key, value) -> this.dependents.put(key, List.copyOf(value)));
        this.questlineDependents = new HashMap<>();
        lineDeps.forEach((key, value) -> this.questlineDependents.put(key, List.copyOf(value)));
        this.exclusiveGroups = new HashMap<>();
        groups.forEach((key, value) -> this.exclusiveGroups.put(key, List.copyOf(value)));
        this.rewardTables = Map.copyOf(rewardTables);
        this.problems = List.copyOf(problems);
    }

    public static QuestBook get() {
        return current;
    }

    public static void set(QuestBook book) {
        current = book;
    }

    /** Sets the book-wide theme, allowed themes and default canvas background; used by the parser. */
    public QuestBook withAppearance(Appearance appearance) {
        this.appearance = appearance;
        return this;
    }

    public Appearance appearance() {
        return appearance;
    }

    public @Nullable Component title() {
        return title;
    }

    public List<Category> categories() {
        return categories;
    }

    public @Nullable Category category(Identifier id) {
        return categoriesById.get(id);
    }

    public List<Questline> questlines() {
        return questlines;
    }

    public @Nullable Questline questline(Identifier id) {
        return questlinesById.get(id);
    }

    public Collection<Quest> quests() {
        return quests.values();
    }

    /** Looks up a quest by canonical id or alias. */
    public @Nullable Quest quest(Identifier id) {
        Quest direct = quests.get(id);
        if (direct != null) {
            return direct;
        }
        Identifier canonical = aliases.get(id);
        return canonical != null ? quests.get(canonical) : null;
    }

    /** A quest's title, or its id made readable when the book has no such quest. */
    public Component questTitle(Identifier id) {
        Quest quest = quest(id);
        return quest != null ? quest.title() : Component.literal(ParseContext.prettify(id.getPath()));
    }

    /** A quest's icon, or {@code fallback} when the book has no such quest or the quest shows none. */
    public ItemStackTemplate questIcon(Identifier id, Item fallback) {
        Quest quest = quest(id);
        ItemStackTemplate icon = quest != null ? quest.displayIcon() : null;
        return icon != null ? icon : new ItemStackTemplate(fallback);
    }

    /** Resolves an alias id to its canonical quest id, or returns {@code id} unchanged. */
    public Identifier resolveQuestId(Identifier id) {
        return aliases.getOrDefault(id, id);
    }

    public Map<Identifier, Identifier> aliases() {
        return aliases;
    }

    public List<Quest> questsIn(Identifier questline) {
        return questsByQuestline.getOrDefault(questline, List.of());
    }

    /** Quests belonging to the given exclusive group. */
    public List<Quest> questsInExclusiveGroup(String group) {
        return exclusiveGroups.getOrDefault(group, List.of());
    }

    /** Quests that list the given quest (or one of its objectives) as a requirement. */
    public List<Identifier> dependentsOf(Identifier quest) {
        return dependents.getOrDefault(quest, List.of());
    }

    /** Quests that require the given questline. */
    public List<Identifier> questlineDependentsOf(Identifier questline) {
        return questlineDependents.getOrDefault(questline, List.of());
    }

    /** Every quest whose unlock status can change when {@code quest} progresses or completes. */
    public List<Identifier> dependentsAffectedBy(Quest quest) {
        List<Identifier> direct = dependentsOf(quest.id());
        List<Identifier> line = questlineDependentsOf(quest.questline());
        if (line.isEmpty()) {
            return direct;
        }
        if (direct.isEmpty()) {
            return line;
        }
        Set<Identifier> merged = new LinkedHashSet<>(direct);
        merged.addAll(line);
        return List.copyOf(merged);
    }

    public Map<Identifier, RewardTable> rewardTables() {
        return rewardTables;
    }

    public @Nullable RewardTable rewardTable(Identifier id) {
        return rewardTables.get(id);
    }

    public List<BookProblem> problems() {
        return problems;
    }
}
