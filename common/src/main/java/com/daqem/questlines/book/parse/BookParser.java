package com.daqem.questlines.book.parse;

import com.daqem.questlines.book.BookProblem;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.QuestDefaults;
import com.daqem.questlines.book.Questline;
import com.daqem.questlines.book.Requirement;
import com.daqem.questlines.book.reward.RewardTable;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.mojang.serialization.DynamicOps;
import net.minecraft.IdentifierException;
import net.minecraft.resources.Identifier;
import net.minecraft.util.GsonHelper;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

/**
 * Builds a {@link QuestBook} from book files.
 * <p>
 * File ids are paths relative to the {@code questlines} folder without extension, for example
 * {@code mypack:getting_started/stone_age}. {@code book.json} configures title, categories and book defaults;
 * {@code _questline.json} describes the questline of its folder; {@code reward_tables/<name>.json} defines reusable
 * reward tables; every other file is a quest whose questline is its folder.
 * <p>
 * Each kind of file has its own parser ({@link BookFileParser}, {@link RewardTableParser}, {@link QuestlineParser},
 * {@link QuestParser}); {@link BookValidator} then checks the references between files. This class sorts the files,
 * runs those steps in order and owns the reference syntax and derived lang keys that the rest of the mod shares.
 */
public final class BookParser {

    public static final String BOOK_FILE = "book";
    public static final String QUESTLINE_FILE = "_questline";
    public static final String REWARD_TABLES_PREFIX = "reward_tables/";

    private final DynamicOps<JsonElement> ops;
    private final List<BookProblem> problems = new ArrayList<>();
    private final Map<Identifier, Identifier> questlineDocuments = new HashMap<>();
    private UnaryOperator<BookProblem> locator = UnaryOperator.identity();
    private Predicate<String> translated = key -> false;

    public BookParser(DynamicOps<JsonElement> ops) {
        this.ops = ops;
    }

    /** Fills in file and line of each problem when the book is built, see {@code BookFiles#locate}. */
    public BookParser locator(UnaryOperator<BookProblem> locator) {
        this.locator = locator;
        return this;
    }

    /**
     * Keys the book's lang files translate. Inline text whose derived key ({@code quest.<ns>.<path>.title}, see
     * {@code /questlines export lang}) is translated becomes a translatable component with the inline text as fallback.
     */
    public BookParser translations(Predicate<String> translated) {
        this.translated = translated;
        return this;
    }

    /** The book files sorted by kind, each in file order; reward tables and questlines keyed by their own id. */
    private record SortedFiles(Map<Identifier, JsonObject> book, Map<Identifier, JsonObject> rewardTables,
                               Map<Identifier, JsonObject> questlines, Map<Identifier, JsonObject> quests) {
    }

    public QuestBook parse(Map<Identifier, JsonObject> files) {
        questlineDocuments.clear();
        SortedFiles sorted = sort(files);

        BookFileParser book = new BookFileParser(ops, translated, problems);
        sorted.book().forEach(book::read);
        Map<Identifier, RewardTable> rewardTables = parseRewardTables(sorted.rewardTables());
        Map<Identifier, Questline> questlines = parseQuestlines(sorted.questlines(), book);
        Map<Identifier, Quest> quests = parseQuests(sorted.quests(), questlines, book, rewardTables);

        BookValidator validator = new BookValidator(problems, questlineDocuments);
        validator.validateQuestlines(questlines, quests, book.categories());
        validator.validateRequirements(questlines, quests);
        problems.replaceAll(locator);
        return new QuestBook(book.title(), book.categories().values(), questlines.values(), quests.values(), rewardTables, problems)
                .withAppearance(book.appearance());
    }

    private SortedFiles sort(Map<Identifier, JsonObject> files) {
        SortedFiles sorted = new SortedFiles(new LinkedHashMap<>(), new LinkedHashMap<>(), new LinkedHashMap<>(), new LinkedHashMap<>());
        files.forEach((id, json) -> {
            if (id.getPath().equals(BOOK_FILE)) {
                sorted.book().put(id, json);
            } else if (id.getPath().startsWith(REWARD_TABLES_PREFIX)) {
                Identifier tableId = Identifier.fromNamespaceAndPath(id.getNamespace(),
                        id.getPath().substring(REWARD_TABLES_PREFIX.length()));
                sorted.rewardTables().put(tableId, json);
            } else if (id.getPath().equals(QUESTLINE_FILE) || id.getPath().endsWith("/" + QUESTLINE_FILE)) {
                sorted.questlines().put(questlineIdOf(id), json);
                questlineDocuments.put(questlineIdOf(id), id);
            } else {
                sorted.quests().put(id, json);
            }
        });
        return sorted;
    }

    /**
     * Tables can reference other tables (crates of another table, nested table rewards), so each table is parsed
     * after the tables it references.
     */
    private Map<Identifier, RewardTable> parseRewardTables(Map<Identifier, JsonObject> files) {
        Map<Identifier, RewardTable> rewardTables = new LinkedHashMap<>();
        Set<Identifier> cyclic = new HashSet<>();
        for (Identifier id : RewardTableParser.tableOrder(files, cyclic)) {
            Identifier document = Identifier.fromNamespaceAndPath(id.getNamespace(), REWARD_TABLES_PREFIX + id.getPath());
            try {
                rewardTables.put(id, RewardTableParser.parse(context(id, rewardTables, document), files.get(id)));
            } catch (RuntimeException e) {
                String message = "Invalid reward table: " + e.getMessage()
                        + (cyclic.contains(id) ? " (reward tables reference each other in a loop)" : "");
                problems.add(new BookProblem(id, true, message, FieldException.fieldOf(e)).inDocument(document));
            }
        }
        return rewardTables;
    }

    private Map<Identifier, Questline> parseQuestlines(Map<Identifier, JsonObject> files, BookFileParser book) {
        Map<Identifier, Questline> questlines = new LinkedHashMap<>();
        files.forEach((id, json) -> {
            QuestDefaults base = book.defaults(id.getNamespace());
            try {
                questlines.put(id, QuestlineParser.parse(context(id, Map.of(), questlineDocuments.get(id)), json, base));
            } catch (RuntimeException e) {
                problems.add(new BookProblem(id, true, "Invalid questline: " + e.getMessage(), FieldException.fieldOf(e))
                        .inDocument(questlineDocuments.get(id)));
            }
        });
        return questlines;
    }

    /** Quests in a folder without a valid {@code _questline} file get an implicit questline. */
    private Map<Identifier, Quest> parseQuests(Map<Identifier, JsonObject> files, Map<Identifier, Questline> questlines,
                                               BookFileParser book, Map<Identifier, RewardTable> rewardTables) {
        QuestParser parser = new QuestParser(problems);
        Map<Identifier, Quest> quests = new LinkedHashMap<>();
        files.forEach((id, json) -> {
            Identifier questlineId = questlineIdOf(id);
            QuestDefaults base = book.defaults(id.getNamespace());
            Questline questline = questlines.computeIfAbsent(questlineId, lid -> QuestlineParser.implicit(lid, base));
            try {
                quests.put(id, parser.parse(context(id, rewardTables, id), questline, json));
            } catch (RuntimeException e) {
                problems.add(new BookProblem(id, true, "Invalid quest: " + e.getMessage(), FieldException.fieldOf(e)));
            }
        });
        return quests;
    }

    /** The context for one document; its warnings become problems of {@code source} in {@code document}. */
    private ParseContext context(Identifier source, Map<Identifier, RewardTable> rewardTables, @Nullable Identifier document) {
        return new ParseContext(ops, source, rewardTables, translated,
                (field, message) -> problems.add(new BookProblem(source, false, message, field).inDocument(document)));
    }

    public List<BookProblem> problems() {
        return problems;
    }

    /** The questline a file belongs to: its folder, or {@code <namespace>:main} for files at the root. */
    public static Identifier questlineIdOf(Identifier file) {
        String path = file.getPath();
        int slash = path.lastIndexOf('/');
        return Identifier.fromNamespaceAndPath(file.getNamespace(), slash < 0 ? "main" : path.substring(0, slash));
    }

    /**
     * Reads one requirement: a string ({@code quest}, {@code @questline} or {@code quest#objective}) or an object
     * with {@code quest}, {@code questline} or {@code objective} and an optional {@code state}.
     */
    public static Requirement parseRequirement(Identifier from, JsonElement element, Requirement.State defaultState) {
        if (element.isJsonPrimitive()) {
            return parseRequirementString(from, element.getAsString(), defaultState);
        }
        if (element.isJsonObject()) {
            return parseRequirementObject(from, element.getAsJsonObject(), defaultState);
        }
        throw new JsonParseException("Invalid requirement: " + element);
    }

    /**
     * {@link #parseRequirement}, or null when {@code element} is not a valid requirement, for editor code that shows
     * documents while they are being typed.
     */
    public static @Nullable Requirement tryParseRequirement(Identifier from, JsonElement element, Requirement.State defaultState) {
        try {
            return parseRequirement(from, element, defaultState);
        } catch (JsonParseException | IdentifierException | IllegalArgumentException e) {
            return null;
        }
    }

    private static Requirement parseRequirementObject(Identifier from, JsonObject obj, Requirement.State defaultState) {
        Requirement.State state = obj.has("state")
                ? Requirement.State.parse("state", GsonHelper.getAsString(obj, "state"))
                : defaultState;
        if (obj.has("questline")) {
            return Requirement.questline(resolveQuestlineReference(from, GsonHelper.getAsString(obj, "questline")), state);
        }
        if (obj.has("quest") && obj.has("objective")) {
            String objectiveId = GsonHelper.getAsString(obj, "objective");
            if (objectiveId.isEmpty()) {
                throw new JsonParseException("Objective requirement needs a non-empty 'objective' id");
            }
            return Requirement.objective(resolveReference(from, GsonHelper.getAsString(obj, "quest")), objectiveId, state);
        }
        if (obj.has("objective")) {
            String raw = GsonHelper.getAsString(obj, "objective");
            int hash = raw.indexOf('#');
            if (hash <= 0 || hash == raw.length() - 1) {
                throw new JsonParseException("Objective requirement '" + raw + "' must be '<quest>#<objective>' or specify both 'quest' and 'objective'");
            }
            return Requirement.objective(resolveReference(from, raw.substring(0, hash)), raw.substring(hash + 1), state);
        }
        if (obj.has("quest")) {
            return parseRequirementString(from, GsonHelper.getAsString(obj, "quest"), state);
        }
        throw new JsonParseException("Requirement object must specify 'quest', 'questline' or 'objective'");
    }

    private static Requirement parseRequirementString(Identifier from, String raw, Requirement.State state) {
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            throw new JsonParseException("Requirement cannot be empty");
        }
        if (trimmed.startsWith("@")) {
            String lineRef = trimmed.substring(1);
            if (lineRef.isEmpty()) {
                throw new JsonParseException("Questline requirement '@' needs a questline id");
            }
            return Requirement.questline(resolveQuestlineReference(from, lineRef), state);
        }
        int hash = trimmed.indexOf('#');
        if (hash >= 0) {
            String questRef = trimmed.substring(0, hash);
            String objectiveId = trimmed.substring(hash + 1);
            if (questRef.isEmpty() || objectiveId.isEmpty()) {
                throw new JsonParseException("Objective requirement '" + raw + "' must be '<quest>#<objective>'");
            }
            return Requirement.objective(resolveReference(from, questRef), objectiveId, state);
        }
        return Requirement.quest(resolveReference(from, trimmed), state);
    }

    /** {@code quest.<ns>.<path>.objective.<id>.title}, the derived key of an objective's title. */
    public static String objectiveKey(Identifier quest, String objectiveId) {
        return ParseContext.langKey("quest", quest, "objective." + objectiveId + ".title");
    }

    /**
     * {@code quest.<ns>.<path>.reward.<index>}, the base of the derived keys of a quest reward: its title is
     * {@code <base>.title}, the options of a choice reward and the entries of an inline random reward add
     * {@code .option.<index>} and {@code .entry.<index>}.
     */
    public static String rewardKey(Identifier quest, int index) {
        return ParseContext.langKey("quest", quest, "reward." + index);
    }

    /** {@code reward_table.<ns>.<path>.entry}: entry {@code i} of a reward table has the title key {@code <base>.<i>.title}. */
    public static String rewardTableEntryKey(Identifier table) {
        return ParseContext.langKey("reward_table", table, "entry");
    }

    /**
     * Resolves a quest reference written in a quest file.
     * <ul>
     *     <li>{@code ns:path/quest} is absolute.</li>
     *     <li>{@code path/quest} is relative to the namespace of the referring quest.</li>
     *     <li>{@code quest} is a sibling in the same questline.</li>
     * </ul>
     */
    public static Identifier resolveReference(Identifier from, String reference) {
        if (reference.contains(":")) {
            return Identifier.parse(reference);
        }
        if (reference.contains("/")) {
            return Identifier.fromNamespaceAndPath(from.getNamespace(), reference);
        }
        String path = from.getPath();
        int slash = path.lastIndexOf('/');
        String folder = slash < 0 ? "" : path.substring(0, slash + 1);
        return Identifier.fromNamespaceAndPath(from.getNamespace(), folder + reference);
    }

    /** {@link #resolveReference}, or null when {@code reference} does not make a valid id. */
    public static @Nullable Identifier tryResolveReference(Identifier from, String reference) {
        try {
            return resolveReference(from, reference);
        } catch (IdentifierException e) {
            return null;
        }
    }

    /** Resolves a questline or category reference ({@code ns:name} or {@code name} in the referring namespace). */
    public static Identifier resolveQuestlineReference(Identifier from, String reference) {
        if (reference.contains(":")) {
            return Identifier.parse(reference);
        }
        return Identifier.fromNamespaceAndPath(from.getNamespace(), reference);
    }
}
