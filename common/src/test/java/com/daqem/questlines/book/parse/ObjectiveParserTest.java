package com.daqem.questlines.book.parse;

import com.daqem.questlines.book.ProgressScope;
import com.daqem.questlines.book.BookProblem;
import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.objective.CustomObjective;
import com.daqem.questlines.book.objective.HaveAdvancementObjective;
import com.daqem.questlines.book.objective.LocationObjective;
import com.daqem.questlines.book.objective.ObjectiveKind;
import com.daqem.questlines.book.objective.QuestObjective;
import com.daqem.questlines.book.objective.StageObjective;
import com.daqem.questlines.book.objective.StatObjective;
import com.daqem.questlines.book.objective.StateTrigger;
import com.daqem.questlines.book.objective.SubmitXpObjective;
import com.daqem.questlines.book.reward.StageReward;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Quest objectives: shared fields, ids and the built-in state and stage types; see {@link ObjectiveParser}. */
class ObjectiveParserTest extends BookParseTestBase {

    @Test
    void objectiveErrorsNameTheObjective() {
        file("line/a", "{\"objectives\": [{\"type\": \"test:dummy\"}, {\"type\": \"test:dummy\", \"count\": \"many\"}]}");
        QuestBook book = parse();
        BookProblem problem = errors(book).getFirst();
        assertEquals("objectives[1].count", problem.field(), problem::toString);
    }

    @Test
    void invalidObjectiveIdIsAnError() {
        file("line/a", "{\"objectives\": [{\"type\": \"checkmark\", \"id\": \"Bad Id\"}]}");
        QuestBook book = parse();
        assertTrue(book.quests().isEmpty());
        assertEquals(1, errors(book).size());
    }

    @Test
    void parsesStateAndManualObjectivesAndAreaGeometry() {
        file("line/prereq", "{\"objectives\": [{\"type\": \"test:dummy\", \"id\": \"o\"}]}");
        file("line/states", """
                {
                  "objectives": [
                    { "type": "submit_xp", "id": "xp_pts", "amount": 50 },
                    { "type": "submit_xp", "id": "xp_lvls", "levels": 3 },
                    { "type": "have_advancement", "id": "adv", "advancement": "minecraft:story/mine_stone" },
                    { "type": "stat", "id": "jumps", "stat": "minecraft:jump", "count": 5 },
                    { "type": "in_dimension", "id": "dim", "dimension": "minecraft:the_nether" },
                    { "type": "in_biome", "id": "bio", "biome": "#minecraft:is_forest" },
                    { "type": "in_structure", "id": "str", "structure": "#minecraft:village" },
                    { "type": "in_area", "id": "box", "min": [0, 60, 0], "max": [10, 70, 10] },
                    { "type": "in_area", "id": "sphere", "center": [5, 65, 5], "radius": 4 },
                    { "type": "quest", "id": "qref", "quest": "prereq" },
                    { "type": "custom", "id": "api", "count": 2 }
                  ]
                }
                """);
        file("line/bad_qref", """
                {
                  "objectives": [
                    { "type": "quest", "id": "missing_q", "quest": "does_not_exist" }
                  ]
                }
                """);
        QuestBook book = parse();
        assertTrue(errors(book).isEmpty(), () -> book.problems().toString());
        Quest states = book.quest(id("line/states"));
        SubmitXpObjective xpPts = (SubmitXpObjective) states.objective("xp_pts");
        SubmitXpObjective xpLvls = (SubmitXpObjective) states.objective("xp_lvls");
        assertEquals(50, xpPts.count());
        assertFalse(xpPts.levels());
        assertEquals(ObjectiveKind.HAND_IN, xpPts.kind());
        assertEquals(3, xpLvls.count());
        assertTrue(xpLvls.levels());

        assertTrue(states.objective("adv") instanceof HaveAdvancementObjective);
        assertTrue(states.objective("jumps") instanceof StatObjective);
        assertEquals(5, states.objective("jumps").count());
        assertTrue(states.objective("dim") instanceof LocationObjective.InDimension);
        assertTrue(states.objective("bio") instanceof LocationObjective.InBiome);
        assertTrue(states.objective("str") instanceof LocationObjective.InStructure);

        LocationObjective.InArea box = (LocationObjective.InArea) states.objective("box");
        assertTrue(box.contains(new Vec3(5, 65, 5)));
        assertFalse(box.contains(new Vec3(11, 65, 5)));

        LocationObjective.InArea sphere = (LocationObjective.InArea) states.objective("sphere");
        assertTrue(sphere.contains(new Vec3(5, 65, 9)));
        assertFalse(sphere.contains(new Vec3(5, 65, 9.1)));

        QuestObjective qref = (QuestObjective) states.objective("qref");
        assertEquals(id("line/prereq"), qref.targetQuest());

        CustomObjective api = (CustomObjective) states.objective("api");
        assertEquals(2, api.count());
        assertEquals(ObjectiveKind.EVENT, api.kind());

        // Event-driven re-checks: only objectives without a matching Knot change event fall back to polling.
        assertEquals(Set.of(StateTrigger.STAT), states.objective("jumps").triggers());
        assertEquals(Set.of(StateTrigger.LOCATION), states.objective("bio").triggers());
        assertEquals(Set.of(StateTrigger.LOCATION), states.objective("dim").triggers());
        assertEquals(Set.of(StateTrigger.POLL), box.triggers());
        assertEquals(Set.of(StateTrigger.POLL), qref.triggers());

        // Unknown quest reference in QuestObjective produces a warning.
        assertTrue(book.problems().stream().anyMatch(p -> !p.error() && p.source().equals(id("line/bad_qref"))));
    }

    @Test
    void otherKeyNamesAreReadAsTheirFields() {
        file("line/aliases", """
                {
                  "objectives": [
                    { "type": "in_area", "id": "box", "from": [0, 60, 0], "to": [10, 70, 10] },
                    { "type": "in_area", "id": "sphere", "pos": [5, 65, 5], "radius": 4 },
                    { "type": "have_advancement", "id": "story_root" }
                  ]
                }
                """);
        QuestBook book = parse();
        assertTrue(errors(book).isEmpty(), () -> book.problems().toString());
        Quest quest = book.quest(id("line/aliases"));
        assertTrue(((LocationObjective.InArea) quest.objective("box")).contains(new Vec3(5, 65, 5)));
        assertFalse(((LocationObjective.InArea) quest.objective("box")).contains(new Vec3(11, 65, 5)));
        assertTrue(((LocationObjective.InArea) quest.objective("sphere")).contains(new Vec3(5, 65, 9)));
        // The objective id doubles as the advancement, as before, but only with a warning.
        HaveAdvancementObjective advancement = (HaveAdvancementObjective) quest.objective("story_root");
        assertEquals(Identifier.parse("minecraft:story_root"), advancement.advancement());
        assertEquals(List.of("objectives[2].id: 'id' is deprecated, use 'advancement'"), book.problems().stream()
                .filter(p -> !p.error()).map(p -> p.field() + ": " + p.message()).toList());
    }

    @Test
    void parsesStagesAndRejectsInvalidNames() {
        file("line/staged", """
                {
                  "objectives": [{ "type": "stage", "id": "ready", "stage": "pack:iron_age" }],
                  "rewards": [
                    { "type": "stage", "stage": "pack:steel_age" },
                    { "type": "stage", "stage": "pack:iron_age", "remove": true },
                    { "type": "stage", "stage": "event/winter", "server": true }
                  ]
                }
                """);
        file("line/bad_stage", """
                { "objectives": [{ "type": "stage", "id": "bad", "stage": "Has Spaces" }] }
                """);
        QuestBook book = parse();
        Quest staged = book.quest(id("line/staged"));
        StageObjective objective = (StageObjective) staged.objective("ready");
        assertEquals("pack:iron_age", objective.stage());
        assertEquals(ObjectiveKind.STATE, objective.kind());
        assertEquals(Set.of(StateTrigger.STAGE), objective.triggers());
        assertFalse(objective.sticky());
        StageReward grant = (StageReward) staged.rewards().get(0);
        StageReward lose = (StageReward) staged.rewards().get(1);
        StageReward server = (StageReward) staged.rewards().get(2);
        assertEquals("pack:steel_age", grant.stage());
        assertFalse(grant.remove());
        assertEquals(ProgressScope.PLAYER, grant.stageScope());
        assertTrue(lose.remove());
        assertEquals(ProgressScope.SERVER, server.stageScope());
        assertTrue(book.problems().stream().anyMatch(p -> !p.error() && p.source().equals(id("line/staged"))
                && "rewards[2].server".equals(p.field()) && p.message().equals("'server' is deprecated, use 'scope: server'")),
                () -> book.problems().toString());
        assertTrue(errors(book).stream().anyMatch(p -> p.source().equals(id("line/bad_stage"))), () -> book.problems().toString());
    }
}
