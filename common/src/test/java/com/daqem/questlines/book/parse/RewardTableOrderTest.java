package com.daqem.questlines.book.parse;

import com.daqem.questlines.api.EditableType;
import com.daqem.questlines.book.BookProblem;
import com.daqem.questlines.book.QuestBook;
import com.daqem.questlines.book.reward.Reward;
import com.daqem.questlines.book.reward.RewardTable;
import com.daqem.questlines.support.TestQuests;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.Identifier;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStackTemplate;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** Reward tables that reference later tables, and the {@code crate} look of a table's Reward Crate. */
class RewardTableOrderTest {

    /**
     * Stands in for the {@code crate} reward, whose class needs a running mod: it references a table the same way. The
     * mod's own reward types need Knot, so tables here hold {@code test:} rewards.
     */
    static final class HoldsTable extends Reward {
        final RewardTable table;

        HoldsTable(RewardTable table) {
            super(null, null);
            this.table = table;
        }

        @Override
        public Identifier type() {
            return Identifier.fromNamespaceAndPath("test", "holds_table");
        }

        @Override
        public void grant(ServerPlayer player) {
        }

        @Override
        protected Component describe() {
            return Component.literal("crate");
        }

        @Override
        protected @Nullable ItemStackTemplate defaultIcon() {
            return null;
        }
    }

    @BeforeAll
    static void registerTestTypes() {
        TestQuests.registerTypes();
        RewardTypes.register("test:holds_table", EditableType.of("table"),
                (context, json, title, icon) -> new HoldsTable(context.rewardTable(json.get("table").getAsString())));
    }

    private final Map<Identifier, JsonObject> files = new LinkedHashMap<>();

    private void table(String name, String json) {
        files.put(id("reward_tables/" + name), JsonParser.parseString(json).getAsJsonObject());
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("pack", path);
    }

    private QuestBook parse() {
        return new BookParser(JsonOps.INSTANCE).parse(files);
    }

    @Test
    void aTableCanHoldTheCrateOfALaterTable() {
        table("a_bundle", "{\"rewards\": [{\"type\": \"test:holds_table\", \"table\": \"z_rare\"}, {\"type\": \"test:reward\"}]}");
        table("m_middle", "{\"rewards\": [{\"type\": \"test:holds_table\", \"table\": \"pack:a_bundle\"}]}");
        table("z_rare", "{\"rewards\": [{\"type\": \"test:reward\"}]}");
        QuestBook book = parse();
        assertTrue(book.problems().stream().noneMatch(BookProblem::error), () -> book.problems().toString());
        assertEquals(3, book.rewardTables().size());
        RewardTable bundle = book.rewardTable(id("a_bundle"));
        HoldsTable crate = assertInstanceOf(HoldsTable.class, bundle.entries().getFirst().reward());
        assertSame(book.rewardTable(id("z_rare")), crate.table);
        HoldsTable middle = assertInstanceOf(HoldsTable.class, book.rewardTable(id("m_middle")).entries().getFirst().reward());
        assertSame(bundle, middle.table);
    }

    @Test
    void tablesInALoopAreReportedAsALoop() {
        table("a", "{\"rewards\": [{\"type\": \"test:holds_table\", \"table\": \"b\"}]}");
        table("b", "{\"rewards\": [{\"type\": \"test:holds_table\", \"table\": \"a\"}]}");
        table("c", "{\"rewards\": [{\"type\": \"test:reward\"}]}");
        QuestBook book = parse();
        assertNotNull(book.rewardTable(id("c")));
        List<BookProblem> errors = book.problems().stream().filter(BookProblem::error).toList();
        assertFalse(errors.isEmpty());
        assertTrue(errors.stream().allMatch(problem -> problem.message().contains("loop")), errors::toString);
    }

    @Test
    void orderPutsReferencedTablesFirstAndMarksLoops() {
        Map<Identifier, JsonObject> tables = new LinkedHashMap<>();
        tables.put(id("first"), JsonParser.parseString("{\"rewards\": [{\"type\": \"crate\", \"table\": \"second\"}]}").getAsJsonObject());
        tables.put(id("second"), JsonParser.parseString("{\"rewards\": [{\"type\": \"loot_table\", \"table\": \"minecraft:chests/x\"}]}").getAsJsonObject());
        tables.put(id("self"), JsonParser.parseString("{\"rewards\": [{\"type\": \"crate\", \"table\": \"self\"}]}").getAsJsonObject());
        Set<Identifier> cyclic = new HashSet<>();
        assertEquals(List.of(id("second"), id("first"), id("self")), RewardTableParser.tableOrder(tables, cyclic));
        assertEquals(Set.of(id("self")), cyclic);
    }

    @Test
    void crateLookIsParsed() {
        table("fancy", """
                { "rewards": [{"type": "test:reward"}],
                  "crate": { "name": "Epic Crate", "color": "#FF5500", "glow": true } }
                """);
        table("plain", "{\"rewards\": [{\"type\": \"test:reward\"}]}");
        table("numeric", "{\"rewards\": [{\"type\": \"test:reward\"}], \"crate\": {\"color\": 255}}");
        QuestBook book = parse();
        assertTrue(book.problems().stream().noneMatch(BookProblem::error), () -> book.problems().toString());
        RewardTable.CrateLook look = book.rewardTable(id("fancy")).crateLook();
        assertNotNull(look);
        assertEquals("Epic Crate", look.name().getString());
        assertEquals(0xFF5500, look.color());
        assertTrue(look.glow());
        assertNull(book.rewardTable(id("plain")).crateLook());
        RewardTable.CrateLook numeric = book.rewardTable(id("numeric")).crateLook();
        assertNull(numeric.name());
        assertEquals(0x0000FF, numeric.color());
        assertFalse(numeric.glow());
    }

    @Test
    void badCrateColorsAreRejected() {
        assertEquals(0xABCDEF, RewardTableParser.parseCrateColor(new JsonPrimitive("abcdef")));
        assertThrows(JsonParseException.class, () -> RewardTableParser.parseCrateColor(new JsonPrimitive("#12345")));
        assertThrows(JsonParseException.class, () -> RewardTableParser.parseCrateColor(new JsonPrimitive("red")));
        table("bad", "{\"rewards\": [{\"type\": \"test:reward\"}], \"crate\": {\"color\": \"red\"}}");
        QuestBook book = parse();
        assertTrue(book.problems().stream().anyMatch(problem -> problem.error() && problem.message().contains("crate.color")));
    }
}
