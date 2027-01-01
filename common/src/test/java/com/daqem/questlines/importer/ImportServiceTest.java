package com.daqem.questlines.importer;

import com.daqem.questlines.progress.QuestProgress;
import com.daqem.questlines.support.TestQuests;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * {@link ImportService.GameValidator}, which checks converted pieces by loading them in a one-quest book, the progress
 * merge and the file lists of a re-import. The command entry points of {@link ImportService} need a running server and
 * are left to in-game tests.
 */
class ImportServiceTest {

    private final ImportValidator validator =
            new ImportService.GameValidator(RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY));

    @BeforeAll
    static void registerTestTypes() {
        TestQuests.registerTypes();
    }

    private static JsonObject json(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    @Test
    void objectivesOfKnownTypesPass() {
        assertNull(validator.objective(json("{ \"id\": \"a\", \"type\": \"test:dummy\", \"count\": 3 }")));
    }

    @Test
    void objectivesOfUnknownTypesFailWithTheBookProblem() {
        String error = validator.objective(json("{ \"id\": \"a\", \"type\": \"mod:no_such_objective\" }"));
        assertNotNull(error);
        assertTrue(error.contains("mod:no_such_objective"), error);
    }

    @Test
    void rewards() {
        assertNull(validator.reward(json("{ \"type\": \"test:reward\" }")));
        // A namespaced unknown type would fall through to the Arc reward registry, which needs a running game.
        String error = validator.reward(json("{ \"type\": \"no_such_reward\" }"));
        assertNotNull(error);
        assertTrue(error.contains("Unknown reward type 'no_such_reward'"), error);
    }

    @Test
    void itemsAreCheckedAgainstTheRegistry() {
        assertNull(validator.item(new JsonPrimitive("minecraft:stone")));
        assertNull(validator.item(json("{ \"id\": \"minecraft:stone\", \"count\": 2 }")));
        String error = validator.item(new JsonPrimitive("mod:missing_item"));
        assertNotNull(error);
        assertTrue(error.contains("mod:missing_item"), error);
    }

    @Test
    void textComponents() {
        assertNull(validator.text(new JsonPrimitive("Plain **Markdown**")));
        assertNull(validator.text(json("{ \"text\": \"Red\", \"color\": \"red\" }")));
        assertNotNull(validator.text(json("{ \"text\": \"Bad\", \"color\": \"not_a_color\" }")));
    }

    @Test
    void validationLeavesTheGivenJsonUntouched() {
        JsonObject objective = json("{ \"id\": \"a\", \"type\": \"test:dummy\" }");
        JsonObject copy = objective.deepCopy();
        validator.objective(objective);
        assertEquals(copy, objective);
    }

    // ------------------------------------------------------------------ progress merge

    private static ProgressImport.QuestRecord record(Map<String, Integer> counts, long completedAt, int completions, boolean claimed) {
        return new ProgressImport.QuestRecord(counts, completedAt, completions, claimed);
    }

    @Test
    void mergeOnlyRaisesObjectiveCounts() {
        QuestProgress progress = new QuestProgress();
        progress.setCount("logs", 5);
        progress.setCount("stone", 1);
        ImportService.merge(progress, record(Map.of("logs", 3, "stone", 4, "dirt", 2), 0, 0, false));
        assertEquals(5, progress.count("logs"), "a lower imported count keeps the player's own");
        assertEquals(4, progress.count("stone"));
        assertEquals(2, progress.count("dirt"));
        assertFalse(progress.isCompleted());
    }

    @Test
    void mergeCompletesOnlyQuestsThatAreNotCompletedYet() {
        QuestProgress open = new QuestProgress();
        ImportService.merge(open, record(Map.of(), 1000, 1, false));
        assertEquals(1000, open.completedAt());

        QuestProgress done = new QuestProgress();
        done.setCompletedAt(500);
        ImportService.merge(done, record(Map.of(), 1000, 0, false));
        assertEquals(500, done.completedAt(), "an earlier completion is kept");
    }

    @Test
    void mergeKeepsTheHigherCompletionCount() {
        QuestProgress progress = new QuestProgress();
        progress.setCompletions(3);
        ImportService.merge(progress, record(Map.of(), 0, 2, false));
        assertEquals(3, progress.completions());
        ImportService.merge(progress, record(Map.of(), 0, 7, false));
        assertEquals(7, progress.completions());
    }

    @Test
    void mergeClaimsOnlyCompletedQuests() {
        QuestProgress unfinished = new QuestProgress();
        ImportService.merge(unfinished, record(Map.of(), 0, 0, true));
        assertFalse(unfinished.isClaimed(), "a claim without a completion is dropped");

        QuestProgress finished = new QuestProgress();
        ImportService.merge(finished, record(Map.of(), 1000, 1, true));
        assertTrue(finished.isCompleted());
        assertTrue(finished.isClaimed(), "the completion of the same record counts");

        QuestProgress unclaimed = new QuestProgress();
        unclaimed.setCompletedAt(500);
        unclaimed.setClaimed(true);
        ImportService.merge(unclaimed, record(Map.of(), 1000, 1, false));
        assertTrue(unclaimed.isClaimed(), "an import never takes a claim back");
    }

    // ------------------------------------------------------------------ re-import file lists

    @Test
    void reimportsReplaceTheEarlierDocumentsOfTheirNamespace() {
        assertEquals(List.of(), ImportService.replacedDocuments(null, "ftbquests"));
        ImportIdMap previous = new ImportIdMap("ftbquests", "ftbquests");
        previous.documents.addAll(List.of("ftbquests:line/a", "other:line/b", "not an id", "ftbquests:_questline"));
        assertEquals(List.of(Identifier.parse("ftbquests:line/a"), Identifier.parse("ftbquests:_questline")),
                ImportService.replacedDocuments(previous, "ftbquests"));
    }

    @Test
    void langFilesDeleteTheEarlierOnesUnlessWrittenAgain() {
        ImportIdMap previous = new ImportIdMap("ftbquests", "ftbquests");
        previous.files.addAll(List.of("ftbquests/lang/en_us.yaml", "ftbquests/lang/de_de.yaml"));
        Map<String, Map<String, String>> lang = new LinkedHashMap<>();
        lang.put("en_us", Map.of("quest.ftbquests.a.title", "A"));
        ImportIdMap ids = new ImportIdMap("ftbquests", "ftbquests");
        ImportResult result = new ImportResult(Map.of(), lang, ids, new ImportReport("test"));

        Map<String, String> files = ImportService.langFiles(previous, result, "ftbquests");
        assertEquals(List.of("ftbquests/lang/en_us.yaml", "ftbquests/lang/de_de.yaml"), List.copyOf(files.keySet()));
        assertTrue(files.get("ftbquests/lang/en_us.yaml").contains("quest.ftbquests.a.title"));
        assertNull(files.get("ftbquests/lang/de_de.yaml"), "a language the new import lacks is deleted");
        assertEquals(List.of("ftbquests/lang/en_us.yaml"), ids.files);
    }
}
