package com.daqem.questlines.book;

import com.daqem.arc.api.condition.ICondition;
import com.daqem.arc.data.condition.AndCondition;
import com.daqem.arc.data.condition.OrCondition;
import com.daqem.questlines.book.reward.ArcReward;
import com.daqem.questlines.book.reward.ChoiceReward;
import com.daqem.questlines.book.reward.QuestUnlockReward;
import com.daqem.questlines.book.reward.RandomReward;
import com.daqem.questlines.book.reward.Reward;
import com.daqem.questlines.book.reward.TableReward;
import com.daqem.questlines.integration.arc.QuestActiveCondition;
import com.daqem.questlines.integration.arc.QuestCompletedCondition;
import com.daqem.questlines.integration.arc.QuestlineProgressCondition;
import com.daqem.questlines.integration.arc.UnlockQuestReward;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import org.jetbrains.annotations.Nullable;

import java.time.Instant;
import java.time.ZoneId;
import java.util.*;
import java.util.function.Predicate;

/**
 * Extra checks for the editor problems panel and {@code /questlines validate}: things that load fine but are probably
 * mistakes. All of them are warnings, and none are logged on load, so a book with quests without rewards still loads
 * cleanly.
 * <ul>
 *     <li>quests that can never unlock (their requirements can never all be met, a condition can never be true, or
 *     their availability window never opens again),</li>
 *     <li>quests without rewards,</li>
 *     <li>{@code translate} keys that no language file on the server knows, and book languages missing keys,</li>
 *     <li>item, block and entity ids or tags that do not exist (or are empty) in the current pack.</li>
 * </ul>
 */
public final class BookLint {

    /** Field names whose string values are ids of a registry, as used by objectives, rewards and Arc conditions. */
    private static final Map<String, Registry<?>> ID_FIELDS = Map.of(
            "item", BuiltInRegistries.ITEM,
            "items", BuiltInRegistries.ITEM,
            "block", BuiltInRegistries.BLOCK,
            "blocks", BuiltInRegistries.BLOCK,
            "entity", BuiltInRegistries.ENTITY_TYPE,
            "entities", BuiltInRegistries.ENTITY_TYPE,
            "entity_type", BuiltInRegistries.ENTITY_TYPE,
            "entity_types", BuiltInRegistries.ENTITY_TYPE);

    private BookLint() {
    }

    /**
     * @param documents    the book documents the book was parsed from, by file id
     * @param translations whether a translation key is known on the server (vanilla, mods and book lang files)
     */
    public static List<BookProblem> lint(QuestBook book, Map<Identifier, JsonObject> documents, Predicate<String> translations) {
        return lint(book, documents, translations, BookTranslations.EMPTY);
    }

    /** Also reports book languages that miss keys the book's {@code en_us} lang file has. */
    public static List<BookProblem> lint(QuestBook book, Map<Identifier, JsonObject> documents, Predicate<String> translations,
                                         BookTranslations bookLang) {
        List<BookProblem> problems = new ArrayList<>();
        bookLang.incomplete().forEach((code, keys) -> problems.add(new BookProblem(
                Identifier.fromNamespaceAndPath("questlines", "lang/" + code), false,
                "Missing " + code + " translations for " + keys.size() + " key(s) of en_us: "
                        + String.join(", ", keys.subList(0, Math.min(5, keys.size()))) + (keys.size() > 5 ? ", ..." : ""),
                null, null, null, 0)));
        unreachable(book, problems);
        for (Quest quest : book.quests()) {
            if (quest.rewards().isEmpty() && quest.onComplete().isEmpty()) {
                problems.add(new BookProblem(quest.id(), false, "Quest has no rewards", "rewards"));
            }
        }
        documents.forEach((id, json) -> {
            Identifier source = sourceOf(id);
            walk(json, "", null, (field, message) -> problems.add(
                    new BookProblem(source, false, message, id, field, null, 0)), translations);
        });
        return problems;
    }

    /** The questline, reward table or quest a document defines, for the problem's source. */
    private static Identifier sourceOf(Identifier document) {
        String path = document.getPath();
        if (path.equals("_questline")) {
            return Identifier.fromNamespaceAndPath(document.getNamespace(), "main");
        }
        if (path.endsWith("/_questline")) {
            return Identifier.fromNamespaceAndPath(document.getNamespace(), path.substring(0, path.length() - "/_questline".length()));
        }
        return document;
    }

    // ---- Unreachable quests ----

    /**
     * Marks quests that can unlock, starting from quests without requirements, until nothing changes. Whatever is
     * left can never unlock. A quest can unlock when its requirements can be met, its availability window opens again
     * and none of its Arc conditions is one that can never be true (see {@link #conditionTruth}); a quest that a
     * reachable quest unlocks with a {@code quest_unlock} reward is reachable whatever it needs. Conditions whose
     * outcome depends on the world or the player are assumed to pass eventually, so only certain dead ends are
     * reported.
     */
    static void unreachable(QuestBook book, List<BookProblem> problems) {
        unreachable(book, problems, System.currentTimeMillis(), ZoneId.systemDefault());
    }

    /** {@link #unreachable(QuestBook, List)} at a given moment and time zone, for availability windows. */
    static void unreachable(QuestBook book, List<BookProblem> problems, long now, ZoneId zone) {
        Set<Identifier> reachable = new HashSet<>();
        boolean changed = true;
        while (changed) {
            changed = false;
            for (Quest quest : book.quests()) {
                if (!reachable.contains(quest.id()) && satisfiable(book, quest, reachable, now, zone)) {
                    reachable.add(quest.id());
                    changed = true;
                }
            }
            for (Quest quest : book.quests()) {
                if (!reachable.contains(quest.id())) {
                    continue;
                }
                for (Identifier target : unlockTargets(quest)) {
                    Quest unlocked = book.quest(target);
                    if (unlocked != null && reachable.add(unlocked.id())) {
                        changed = true;
                    }
                }
            }
        }
        for (Quest quest : book.quests()) {
            if (reachable.contains(quest.id())) {
                continue;
            }
            String why = exclusiveConflict(book, quest);
            if (why == null) {
                why = closedForGood(quest, now, zone);
            }
            if (why == null) {
                why = blockingCondition(book, quest, reachable);
            }
            if (why == null) {
                List<String> blocked = new ArrayList<>();
                for (Requirement req : quest.requires()) {
                    if (!met(book, req, reachable)) {
                        blocked.add(req.describe());
                    }
                }
                why = "it needs " + String.join(", ", blocked) + ", which can never be done";
            }
            problems.add(new BookProblem(quest.id(), false, "Quest can never unlock: " + why, field(why)));
        }
    }

    private static String field(String why) {
        if (why.startsWith("its availability")) {
            return "available";
        }
        return why.startsWith("its condition") ? "conditions" : "requires";
    }

    private static boolean satisfiable(QuestBook book, Quest quest, Set<Identifier> reachable, long now, ZoneId zone) {
        if (exclusiveConflict(book, quest) != null || closedForGood(quest, now, zone) != null
                || blockingCondition(book, quest, reachable) != null) {
            return false;
        }
        int met = 0;
        for (Requirement req : quest.requires()) {
            if (met(book, req, reachable)) {
                met++;
            }
        }
        int total = quest.requires().size();
        return switch (quest.requirementMode().kind()) {
            case ALL -> met == total;
            case ANY -> total == 0 || met > 0;
            case AT_LEAST -> total == 0 || met >= Math.min(quest.requirementMode().count(), total)
                    && quest.requirementMode().count() <= total;
        };
    }

    /**
     * Why a quest's availability window never opens again after {@code now}, or null when it is open or opens later.
     * Dates that lie in the past and scheduled windows that never fall between {@code available_from} and
     * {@code available_until} are dead ends; schedules that never fire are already rejected when the book loads.
     */
    static @Nullable String closedForGood(Quest quest, long now, ZoneId zone) {
        QuestTiming timing = quest.timing();
        if (!timing.windowed() || timing.isOpen(now, zone) || timing.nextOpening(now, zone) > 0) {
            return null;
        }
        if (timing.availableUntil() > 0 && timing.availableUntil() <= now) {
            return "its availability window ended at " + Instant.ofEpochMilli(timing.availableUntil()).atZone(zone).toLocalDateTime();
        }
        return "its availability schedule '" + timing.windowSchedule() + "' never opens between available_from and available_until";
    }

    /** What a condition can still be: never true, always true, or either (depends on the world, player or time). */
    enum Truth {
        NEVER, ALWAYS, UNKNOWN;

        Truth not() {
            return this == NEVER ? ALWAYS : this == ALWAYS ? NEVER : UNKNOWN;
        }
    }

    /** The first of a quest's conditions that can never be true, described, or null. */
    private static @Nullable String blockingCondition(QuestBook book, Quest quest, Set<Identifier> reachable) {
        for (int i = 0; i < quest.conditions().size(); i++) {
            ICondition condition = quest.conditions().get(i);
            if (conditionTruth(book, condition, reachable) == Truth.NEVER) {
                return "its condition " + (i + 1) + " (" + describe(condition) + ") can never be true";
            }
        }
        return null;
    }

    /**
     * Whether a condition can be true, given the quests that can be reached. Only Questlines' own conditions and
     * Arc's {@code and}/{@code or} groups are understood; every other condition, such as a biome, an item or a stage,
     * is {@link Truth#UNKNOWN}. {@code quest_completed} and {@code quest_active} of a quest that does not exist or can
     * never unlock are never true, and so is {@code questline_progress} that asks for more quests than can be done.
     */
    static Truth conditionTruth(QuestBook book, ICondition condition, Set<Identifier> reachable) {
        Truth truth = rawTruth(book, condition, reachable);
        return condition.isInverted() ? truth.not() : truth;
    }

    private static Truth rawTruth(QuestBook book, ICondition condition, Set<Identifier> reachable) {
        if (condition instanceof AndCondition and) {
            boolean always = true;
            for (ICondition child : and.getConditions()) {
                Truth truth = conditionTruth(book, child, reachable);
                if (truth == Truth.NEVER) {
                    return Truth.NEVER;
                }
                always &= truth == Truth.ALWAYS;
            }
            return always ? Truth.ALWAYS : Truth.UNKNOWN;
        }
        if (condition instanceof OrCondition or) {
            boolean never = true;
            for (ICondition child : or.getConditions()) {
                Truth truth = conditionTruth(book, child, reachable);
                if (truth == Truth.ALWAYS) {
                    return Truth.ALWAYS;
                }
                never &= truth == Truth.NEVER;
            }
            return never ? Truth.NEVER : Truth.UNKNOWN;
        }
        if (condition instanceof QuestCompletedCondition completed) {
            return reachable(book, completed.questId(), reachable) ? Truth.UNKNOWN : Truth.NEVER;
        }
        if (condition instanceof QuestActiveCondition active) {
            return reachable(book, active.questId(), reachable) ? Truth.UNKNOWN : Truth.NEVER;
        }
        if (condition instanceof QuestlineProgressCondition progress) {
            List<Quest> members = book.questsIn(progress.questlineId());
            if (members.isEmpty()) {
                return Truth.NEVER;
            }
            long doable = members.stream().filter(member -> reachable.contains(member.id())).count();
            if (progress.minCount() > 0 && doable < progress.minCount()) {
                return Truth.NEVER;
            }
            if (progress.minPercent() > 0) {
                return doable * 100.0 / members.size() >= progress.minPercent() ? Truth.UNKNOWN : Truth.NEVER;
            }
            if (progress.minCount() > 0) {
                return Truth.UNKNOWN;
            }
            return met(book, Requirement.questline(progress.questlineId(), Requirement.State.COMPLETED), reachable)
                    ? Truth.UNKNOWN : Truth.NEVER;
        }
        return Truth.UNKNOWN;
    }

    private static boolean reachable(QuestBook book, Identifier questId, Set<Identifier> reachable) {
        Quest quest = book.quest(questId);
        return quest != null && reachable.contains(quest.id());
    }

    private static String describe(ICondition condition) {
        String type = condition.getClass().getSimpleName();
        String detail = switch (condition) {
            case QuestCompletedCondition completed -> "quest_completed " + completed.questId();
            case QuestActiveCondition active -> "quest_active " + active.questId();
            case QuestlineProgressCondition progress -> "questline_progress " + progress.questlineId();
            case AndCondition ignored -> "and";
            case OrCondition ignored -> "or";
            default -> type;
        };
        return (condition.isInverted() ? "not " : "") + detail;
    }

    /** Quests a quest unlocks for good through {@code quest_unlock} rewards, including choice options and tables. */
    private static List<Identifier> unlockTargets(Quest quest) {
        List<Identifier> targets = new ArrayList<>();
        for (Reward reward : quest.rewards()) {
            collectUnlocks(reward, targets, 0);
        }
        for (Reward reward : quest.onComplete()) {
            collectUnlocks(reward, targets, 0);
        }
        return targets;
    }

    private static void collectUnlocks(Reward reward, List<Identifier> into, int depth) {
        if (depth > 4) {
            return;
        }
        switch (reward) {
            case QuestUnlockReward unlock -> into.add(unlock.targetQuest());
            case ArcReward arc when arc.arcReward() instanceof UnlockQuestReward unlock -> into.add(unlock.questId());
            case ChoiceReward choice -> choice.options().forEach(option -> collectUnlocks(option, into, depth + 1));
            case RandomReward random -> random.table().entries().forEach(entry -> collectUnlocks(entry.reward(), into, depth + 1));
            case TableReward table -> table.table().entries().forEach(entry -> collectUnlocks(entry.reward(), into, depth + 1));
            default -> {
            }
        }
    }

    private static boolean met(QuestBook book, Requirement req, Set<Identifier> reachable) {
        if (req.kind() != Requirement.Kind.QUESTLINE) {
            return reachable.contains(req.target());
        }
        List<Quest> members = book.questsIn(req.target());
        if (req.state() == Requirement.State.STARTED) {
            return members.stream().anyMatch(member -> reachable.contains(member.id()));
        }
        List<Quest> required = members.stream().filter(member -> !member.optional()).toList();
        return (required.isEmpty() ? members : required).stream().allMatch(member -> reachable.contains(member.id()));
    }

    /** A quest that needs two completed quests of the same exclusive group can never unlock. */
    private static @Nullable String exclusiveConflict(QuestBook book, Quest quest) {
        if (quest.requirementMode().kind() != RequirementMode.Kind.ALL) {
            return null;
        }
        Map<String, Identifier> groups = new HashMap<>();
        for (Requirement req : quest.requires()) {
            if (req.kind() != Requirement.Kind.QUEST || req.state() != Requirement.State.COMPLETED) {
                continue;
            }
            Quest target = book.quest(req.target());
            if (target == null || target.exclusiveGroup() == null) {
                continue;
            }
            Identifier other = groups.putIfAbsent(target.exclusiveGroup(), target.id());
            if (other != null) {
                return "it needs both " + other + " and " + target.id() + ", but only one quest of exclusive group '"
                        + target.exclusiveGroup() + "' can be completed";
            }
        }
        return null;
    }

    // ---- Ids and translation keys ----

    private interface Report {
        void add(String field, String message);
    }

    private static void walk(JsonElement element, String path, @Nullable String key, Report report,
                             Predicate<String> translations) {
        if (element.isJsonObject()) {
            JsonObject object = element.getAsJsonObject();
            if (object.has("translate") && object.get("translate").isJsonPrimitive()) {
                String translate = object.get("translate").getAsString();
                if (!object.has("fallback") && !translations.test(translate)) {
                    report.add(join(path, "translate"), "Missing translation for '" + translate + "'");
                }
            }
            for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
                walk(entry.getValue(), join(path, entry.getKey()), entry.getKey(), report, translations);
            }
        } else if (element.isJsonArray()) {
            JsonArray array = element.getAsJsonArray();
            for (int i = 0; i < array.size(); i++) {
                walk(array.get(i), path + "[" + i + "]", key, report, translations);
            }
        } else if (key != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            Registry<?> registry = ID_FIELDS.get(key);
            if (registry != null) {
                String problem = checkId(registry, element.getAsString().trim());
                if (problem != null) {
                    report.add(path, problem);
                }
            }
        }
    }

    /** Null when {@code raw} is a known id or a non-empty tag of {@code registry}; otherwise what is wrong. */
    static @Nullable String checkId(Registry<?> registry, String raw) {
        String kind = kindName(registry);
        if (raw.startsWith("#")) {
            Identifier tag = Identifier.tryParse(raw.substring(1));
            if (tag == null) {
                return "Invalid " + kind + " tag '" + raw + "'";
            }
            return tagProblem(registry, tag, kind, raw);
        }
        Identifier id = Identifier.tryParse(raw);
        if (id == null || raw.isEmpty()) {
            return null; // not an id; the parser reports malformed values
        }
        return registry.getOptional(id).isPresent() ? null : "Unknown " + kind + " '" + raw + "' (not in the current pack)";
    }

    private static <T> @Nullable String tagProblem(Registry<T> registry, Identifier tag, String kind, String raw) {
        TagKey<T> key = TagKey.create(registry.key(), tag);
        var holders = registry.get(key);
        if (holders.isEmpty()) {
            return "Unknown " + kind + " tag '" + raw + "' (not in the current pack)";
        }
        return holders.get().size() == 0 ? "The " + kind + " tag '" + raw + "' is empty in the current pack" : null;
    }

    private static String kindName(Registry<?> registry) {
        ResourceKey<? extends Registry<?>> key = registry.key();
        if (key.equals(Registries.ITEM)) return "item";
        if (key.equals(Registries.BLOCK)) return "block";
        if (key.equals(Registries.ENTITY_TYPE)) return "entity";
        return key.identifier().getPath();
    }

    private static String join(String path, String key) {
        return path.isEmpty() ? key : path + "." + key;
    }
}
