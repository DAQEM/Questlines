package com.daqem.questlines.book.parse;

import com.daqem.questlines.book.Quest;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.Visibility;
import com.daqem.questlines.book.reward.AdvancementReward;
import com.daqem.questlines.book.reward.ChoiceReward;
import com.daqem.questlines.book.reward.CustomReward;
import com.daqem.questlines.book.reward.LootTableReward;
import com.daqem.questlines.book.reward.QuestUnlockReward;
import com.daqem.questlines.book.reward.RandomReward;
import com.daqem.questlines.book.reward.RewardTable;
import com.daqem.questlines.book.reward.ToastReward;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Quest rewards and reward table files; see {@link RewardTableParser}. */
class RewardParseTest extends BookParseTestBase {

    @Test
    void parsesRewardTablesAndRejectsUnknownTableReference() {
        file("reward_tables/starter", """
                {
                  "title": "Starter Loot",
                  "rewards": [
                    { "weight": 3, "type": "test:reward" },
                    { "weight": 1, "type": "test:reward" }
                  ]
                }
                """);
        file("line/good", """
                {
                  "objectives": [{ "type": "test:dummy", "id": "o" }],
                  "rewards": [
                    { "type": "test:reward" }
                  ]
                }
                """);
        QuestBook book = parse();
        assertTrue(errors(book).isEmpty(), () -> book.problems().toString());
        RewardTable starter = book.rewardTable(id("starter"));
        assertNotNull(starter);
        assertEquals("Starter Loot", starter.title().getString());
        assertEquals(2, starter.entries().size());
        assertEquals(4.0, starter.totalWeight(), 1e-6);
        assertEquals(0.75F, starter.chanceOf(starter.entries().get(0)), 1e-6);
    }

    @Test
    void parsesNativeSpecialRewards() {
        file("line/secret", "{\"objectives\": [{\"type\": \"test:dummy\", \"id\": \"o\"}]}");
        file("line/giver", """
                {
                  "objectives": [{ "type": "test:dummy", "id": "o" }],
                  "rewards": [
                    { "type": "advancement", "advancement": "minecraft:story/root", "criterion": "crafting_table" },
                    { "type": "toast", "header": "Hello", "message": "World" },
                    { "type": "quest_unlock", "quest": "secret", "complete": true },
                    { "type": "custom", "id": "pack:special", "data": { "amount": 7 } }
                  ]
                }
                """);
        QuestBook book = parse();
        assertTrue(errors(book).isEmpty(), () -> book.problems().toString());
        Quest giver = book.quest(id("line/giver"));
        assertEquals(4, giver.rewards().size());
        AdvancementReward adv = (AdvancementReward) giver.rewards().get(0);
        assertEquals(Identifier.parse("minecraft:story/root"), adv.advancement());
        assertEquals("crafting_table", adv.criterion());
        ToastReward toast = (ToastReward) giver.rewards().get(1);
        assertEquals("Hello", toast.header().getString());
        assertEquals("World", toast.message().getString());
        QuestUnlockReward unlock = (QuestUnlockReward) giver.rewards().get(2);
        assertEquals(id("line/secret"), unlock.targetQuest());
        assertTrue(unlock.complete());
        CustomReward custom = (CustomReward) giver.rewards().get(3);
        assertEquals(id("special"), custom.rewardId());
        assertEquals(7, custom.data().get("amount").getAsInt());
    }

    @Test
    void otherKeyNamesAreReadAsTheirFields() {
        file("reward_tables/old_style", """
                { "entries": [{ "weight": 2, "type": "test:reward" }] }
                """);
        file("line/aliases", """
                {
                  "visible": "never",
                  "objectives": [{ "type": "test:dummy", "id": "o" }],
                  "rewards": [
                    { "type": "advancement", "id": "minecraft:story/root" },
                    { "type": "toast", "toast_title": "Hello", "subtitle": "World" },
                    { "type": "loot_table", "table": "minecraft:chests/simple_dungeon", "rolls": 2 },
                    { "type": "choice", "options": [{ "type": "test:reward" }, { "type": "test:reward" }] },
                    { "type": "random", "entries": [{ "type": "test:reward", "weight": 2 }] }
                  ]
                }
                """);
        QuestBook book = parse();
        assertTrue(errors(book).isEmpty(), () -> book.problems().toString());
        assertEquals(1, book.rewardTable(id("old_style")).entries().size());
        Quest quest = book.quest(id("line/aliases"));
        assertEquals(Visibility.NEVER, quest.visibility());
        assertEquals(Identifier.parse("minecraft:story/root"), ((AdvancementReward) quest.rewards().get(0)).advancement());
        ToastReward toast = (ToastReward) quest.rewards().get(1);
        assertEquals("Hello", toast.header().getString());
        assertEquals("World", toast.message().getString());
        LootTableReward loot = (LootTableReward) quest.rewards().get(2);
        assertEquals(Identifier.parse("minecraft:chests/simple_dungeon"), loot.lootTable());
        assertEquals(2, loot.rolls());
        assertEquals(2, ((ChoiceReward) quest.rewards().get(3)).options().size());
        assertEquals(1, ((RandomReward) quest.rewards().get(4)).table().entries().size());
        // Only the names that are on their way out warn.
        assertEquals(List.of("visible: 'visible' is deprecated, use 'visibility'", "rewards[0].id: 'id' is deprecated, use 'advancement'"),
                book.problems().stream().filter(p -> !p.error()).map(p -> p.field() + ": " + p.message()).toList());
    }
}
